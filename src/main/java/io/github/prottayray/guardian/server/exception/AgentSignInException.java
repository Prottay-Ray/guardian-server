package io.github.prottayray.guardian.server.exception;

import io.github.prottayray.guardian.server.enums.AgentSignInProblem;
import java.io.Serial;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

// Spring Security only passes on failures of this kind.
@Getter
public class AgentSignInException extends OAuth2AuthenticationException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final AgentSignInProblem problem;

    public AgentSignInException(AgentSignInProblem problem) {
        this(problem, null);
    }

    public AgentSignInException(AgentSignInProblem problem, @Nullable Throwable cause) {
        super(new OAuth2Error(problem.name()), problem.name(), cause);
        this.problem = problem;
    }
}
