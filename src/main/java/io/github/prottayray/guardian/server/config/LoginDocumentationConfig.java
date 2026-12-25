package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.constant.ApiDocumentation;
import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.security.LoginRequests;
import io.github.prottayray.guardian.server.util.ProblemSchemas;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Spring Security answers these two requests before a controller could, so nothing else describes them.
@Configuration(proxyBeanMethods = false)
public class LoginDocumentationConfig {

    private static final String PASSWORD_PARAMETER = "password";
    private static final String DONE = "204";
    private static final ApiResponse FORBIDDEN =
            ProblemSchemas.response(List.of(ErrorCode.ACCESS_DENIED, ErrorCode.NETWORK_NOT_ALLOWED));
    private static final ApiResponse NO_CONTENT = new ApiResponse().description("No Content");

    @Bean
    OpenApiCustomizer loginAndLogout() {
        return document -> {
            document.path(ApiPaths.LOGIN, new PathItem().post(login()));
            document.path(ApiPaths.LOGOUT, new PathItem().post(logout()));
        };
    }

    private static Operation login() {
        ObjectSchema form = new ObjectSchema();
        form.addProperty(LoginRequests.EMAIL_PARAMETER, new StringSchema())
                .addProperty(PASSWORD_PARAMETER, new StringSchema());
        form.setRequired(List.of(LoginRequests.EMAIL_PARAMETER, PASSWORD_PARAMETER));
        MediaType body = new MediaType().schema(form);
        return new Operation()
                .operationId("login")
                .addTagsItem(ApiDocumentation.SIGN_IN)
                .summary("Sign in with email and password")
                .description("Starts a session. The CSRF token changes, so get a new one afterwards.")
                .security(List.of())
                .requestBody(new RequestBody()
                        .required(true)
                        .content(new Content().addMediaType("application/x-www-form-urlencoded", body)))
                .responses(new ApiResponses()
                        .addApiResponse(DONE, NO_CONTENT)
                        .addApiResponse("401", ProblemSchemas.response(List.of(ErrorCode.INVALID_CREDENTIALS)))
                        .addApiResponse("403", FORBIDDEN)
                        .addApiResponse("429", ProblemSchemas.response(List.of(ErrorCode.RATE_LIMITED)))
                        .addApiResponse("503", ProblemSchemas.response(List.of(ErrorCode.DEPENDENCY_UNAVAILABLE))));
    }

    private static Operation logout() {
        return new Operation()
                .operationId("logout")
                .addTagsItem(ApiDocumentation.SIGN_IN)
                .summary("End the session")
                .security(List.of())
                .responses(new ApiResponses().addApiResponse(DONE, NO_CONTENT).addApiResponse("403", FORBIDDEN));
    }
}
