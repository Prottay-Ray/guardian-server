package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.exception.DataFailures;
import io.github.prottayray.guardian.server.security.CallerArgumentResolver;
import io.github.prottayray.guardian.server.security.ExpressionWorkInterceptor;
import io.github.prottayray.guardian.server.security.RateLimitInterceptor;
import io.github.prottayray.guardian.server.security.RecentAuthenticationInterceptor;
import io.github.prottayray.guardian.server.util.StrictJson;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.HttpMessageConverters;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final RateLimitInterceptor rateLimitInterceptor;
    private final RecentAuthenticationInterceptor recentAuthenticationInterceptor;
    private final ExpressionWorkInterceptor expressionWorkInterceptor;
    private final JsonMapper jsonMapper;

    @Override
    public void configureMessageConverters(HttpMessageConverters.ServerBuilder builder) {
        builder.withJsonConverter(new JacksonJsonHttpMessageConverter(StrictJson.from(jsonMapper)));
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rateLimitInterceptor);
        registry.addInterceptor(recentAuthenticationInterceptor);
        registry.addInterceptor(expressionWorkInterceptor);
    }

    /*
     * Spring takes a connection that PostgreSQL closed for one that the client closed, and answers with an empty 500.
     * OutageFilter gets the failure instead.
     */
    @Override
    public void extendHandlerExceptionResolvers(List<HandlerExceptionResolver> resolvers) {
        resolvers.add(0, (request, response, handler, exception) -> {
            if (exception instanceof RuntimeException failure && DataFailures.isOutage(failure)) {
                throw failure;
            }
            return null;
        });
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new CallerArgumentResolver());
    }
}
