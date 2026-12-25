package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.constant.ApiDocumentation;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    static {
        SpringDocUtils.getConfig().addRequestWrapperToIgnore(SessionIdentity.class, SdkIdentity.class);
    }

    @Bean
    OpenAPI documentation(ObjectProvider<BuildProperties> build) {
        BuildProperties properties = build.getIfAvailable();
        return new OpenAPI()
                .info(new Info()
                        .title("Guardian")
                        .description(ApiDocumentation.OVERVIEW)
                        .version(properties == null ? "unknown" : properties.getVersion()))
                .components(new Components()
                        .addSecuritySchemes(ApiDocumentation.SESSION, apiKey(SecurityScheme.In.COOKIE, "SESSION"))
                        .addSecuritySchemes(
                                ApiDocumentation.SDK_SIGNATURE, apiKey(SecurityScheme.In.HEADER, "X-Signature")))
                .addSecurityItem(new SecurityRequirement().addList(ApiDocumentation.SESSION));
    }

    private static SecurityScheme apiKey(SecurityScheme.In location, String name) {
        return new SecurityScheme()
                .type(SecurityScheme.Type.APIKEY)
                .in(location)
                .name(name);
    }
}
