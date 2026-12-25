package io.github.prottayray.guardian.server.exception;

import io.github.prottayray.guardian.server.enums.SsoProblem;
import java.io.Serial;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

@Getter
public class SsoException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final SsoProblem problem;

    public SsoException(SsoProblem problem) {
        this(problem, null);
    }

    public SsoException(SsoProblem problem, @Nullable Throwable cause) {
        super(problem.name(), cause);
        this.problem = problem;
    }
}
