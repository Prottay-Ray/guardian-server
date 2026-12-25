package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.service.ExpressionWorkService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

// Reading many large bodies at once only to refuse them would also slow down everybody else.
@Component
@RequiredArgsConstructor
public class ExpressionWorkInterceptor implements HandlerInterceptor {

    private final ExpressionWorkService expressionWork;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (checksExpressions(handler)) {
            Caller.current().ifPresent(expressionWork::enter);
        }
        return true;
    }

    @Override
    public void afterCompletion(
            HttpServletRequest request, HttpServletResponse response, Object handler, @Nullable Exception exception) {
        if (checksExpressions(handler)) {
            Caller.current().ifPresent(expressionWork::leave);
        }
    }

    private static boolean checksExpressions(Object handler) {
        return handler instanceof HandlerMethod method && method.hasMethodAnnotation(ChecksExpressions.class);
    }
}
