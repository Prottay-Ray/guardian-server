package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.security.RateLimited;
import io.github.prottayray.guardian.server.security.RequiresRecentAuthentication;
import io.github.prottayray.guardian.server.util.ProblemSchemas;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.models.Operation;
import java.lang.annotation.Annotation;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.method.HandlerMethod;

// Documents the errors of every endpoint: those named by @ApiErrors, and those that follow from its form and access.
@Configuration(proxyBeanMethods = false)
public class ErrorResponseConfig {

    private static final String PATH_PARAMETER = "path";

    @Bean
    OperationCustomizer errorResponses() {
        return (operation, handler) -> {
            Set<ErrorCode> codes = errorsOfForm(operation);
            codes.addAll(errorsOfAccess(handler));
            ApiErrors particular = handler.getMethodAnnotation(ApiErrors.class);
            if (particular != null) {
                codes.addAll(Arrays.asList(particular.value()));
            }
            codes.stream()
                    .collect(Collectors.groupingBy(ErrorCode::getStatus, TreeMap::new, Collectors.toList()))
                    .forEach((status, sameStatus) -> operation
                            .getResponses()
                            .addApiResponse(String.valueOf(status.value()), ProblemSchemas.response(sameStatus)));
            return operation;
        };
    }

    @Bean
    OpenApiCustomizer problemSchemas() {
        return document -> ProblemSchemas.all().forEach(document.getComponents()::addSchemas);
    }

    private static Set<ErrorCode> errorsOfForm(Operation operation) {
        Set<ErrorCode> codes = EnumSet.of(ErrorCode.DEPENDENCY_UNAVAILABLE);
        boolean hasParameters = operation.getParameters() != null;
        if (hasParameters || operation.getRequestBody() != null) {
            codes.add(ErrorCode.INVALID_REQUEST);
        }
        if (hasParameters
                && operation.getParameters().stream().anyMatch(parameter -> PATH_PARAMETER.equals(parameter.getIn()))) {
            codes.add(ErrorCode.NOT_FOUND);
        }
        return codes;
    }

    // Where a request comes from and who sends it is checked before anything else.
    private static Set<ErrorCode> errorsOfCaller(HandlerMethod handler) {
        // Only the SDK endpoints name another way to authenticate.
        if (handler.getBeanType().isAnnotationPresent(SecurityRequirement.class)) {
            return EnumSet.of(ErrorCode.SDK_AUTHENTICATION_FAILED, ErrorCode.SERVER_BUSY);
        }
        return isOpen(handler)
                ? EnumSet.of(ErrorCode.NETWORK_NOT_ALLOWED)
                : EnumSet.of(ErrorCode.NETWORK_NOT_ALLOWED, ErrorCode.UNAUTHENTICATED);
    }

    private static Set<ErrorCode> errorsOfAccess(HandlerMethod handler) {
        Set<ErrorCode> codes = errorsOfCaller(handler);
        // Everything but a read needs a CSRF token.
        boolean writes = !handler.hasMethodAnnotation(GetMapping.class);
        if (writes || isAnnotated(handler, AdminOnly.class)) {
            codes.add(ErrorCode.ACCESS_DENIED);
        }
        // Two people can change the same thing at once.
        if (writes && !isOpen(handler)) {
            codes.add(ErrorCode.CONFLICT);
        }
        if (isAnnotated(handler, RequiresRecentAuthentication.class)) {
            codes.add(ErrorCode.REAUTHENTICATION_REQUIRED);
        }
        if (isAnnotated(handler, RateLimited.class)) {
            codes.add(ErrorCode.RATE_LIMITED);
        }
        return codes;
    }

    private static boolean isOpen(HandlerMethod handler) {
        return handler.hasMethodAnnotation(SecurityRequirements.class);
    }

    private static boolean isAnnotated(HandlerMethod handler, Class<? extends Annotation> annotation) {
        return handler.hasMethodAnnotation(annotation)
                || AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), annotation);
    }
}
