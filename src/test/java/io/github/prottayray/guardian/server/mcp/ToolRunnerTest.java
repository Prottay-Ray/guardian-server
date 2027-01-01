package io.github.prottayray.guardian.server.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import io.github.prottayray.guardian.server.model.AgentAccess;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.service.ExpressionWorkService;
import io.github.prottayray.guardian.server.service.MeterService;
import jakarta.validation.Validation;
import jakarta.validation.constraints.Size;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class ToolRunnerTest {

    record Arguments(@Size(max = 5) String name) {}

    private final ToolRunner runner = new ToolRunner(
            JsonMapper.builder().build(),
            Validation.buildDefaultValidatorFactory().getValidator(),
            mock(MeterService.class),
            new ExpressionWorkService());

    @BeforeEach
    void signIn() {
        Caller caller = new Caller(1, 0, false, new AgentAccess(1, false, false, null));
        SecurityContextHolder.getContext()
                .setAuthentication(new PreAuthenticatedAuthenticationToken(caller, null, List.of()));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void whenToolFailsUnexpectedly_thenOnlyTheLogSaysWhy(CapturedOutput output) {
        ToolAnswer answer = run(new IllegalStateException("inside of the server"));

        assertThat(answer.failed()).isTrue();
        assertThat(answer.text()).contains("UNEXPECTED_FAILURE").doesNotContain("inside", "Exception");
        assertThat(output).contains("inside of the server", "\tat ");
    }

    @Test
    void whenFailureIsExpected_thenItIsOneLineInTheLog(CapturedOutput output) {
        assertThat(run(new ObjectOptimisticLockingFailureException("Flow", 1)).text())
                .contains("CONFLICT");
        assertThat(run(new QueryTimeoutException("Redis command timed out")).text())
                .contains("DEPENDENCY_UNAVAILABLE")
                .doesNotContain("Redis");
        assertThat(output)
                .contains("Rejected concurrent write of test", "Redis command timed out")
                .doesNotContain("\tat ");
    }

    @Test
    void whenDatabaseCannotStoreValue_thenAgentLearnsThatItIsTheArgument() {
        SQLException zeroByte = new SQLException("invalid byte sequence", "22021");

        assertThat(run(new DataIntegrityViolationException("insert into flow", zeroByte))
                        .text())
                .contains("INVALID_REQUEST", "characters that cannot be stored")
                .doesNotContain("insert");
    }

    @Test
    void whenArgumentIsTooLong_thenAnswerNamesIt() {
        ToolAnswer answer = runner.run(tool(new IllegalStateException("never called")), Map.of("name", "too long"));

        assertThat(answer.text()).contains("INVALID_REQUEST", "\"field\":\"name\"");
    }

    private ToolAnswer run(RuntimeException failure) {
        return runner.run(tool(failure), Map.of("name", "x"));
    }

    private static AgentTool<Arguments> tool(RuntimeException failure) {
        return new AgentTool<>("test", null, Arguments.class, (arguments, caller) -> {
            throw failure;
        });
    }
}
