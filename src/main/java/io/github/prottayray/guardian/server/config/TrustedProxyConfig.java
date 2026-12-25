package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.model.NetworkRange;
import io.github.prottayray.guardian.server.properties.NetworkProperties;
import java.util.List;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.valves.RemoteIpValve;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/*
 * Everyone can send X-Forwarded-For, so it only counts when a trusted proxy sent it. Tomcat reads it from the end and
 * takes the first address that is not such a proxy. Its own default would trust every private address.
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
public class TrustedProxyConfig {

    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> trustedProxies(NetworkProperties properties) {
        List<NetworkRange> proxies = properties.trustedProxies();
        if (proxies.isEmpty()) {
            if (!properties.consoleNetworks().isEmpty()) {
                log.warn("The console is limited to some networks, but no proxy is trusted. "
                        + "Behind a proxy, everyone would seem to have its address");
            }
            return factory -> {};
        }
        RemoteIpValve valve = new RemoteIpValve();
        valve.setInternalProxies(proxies.stream().map(NetworkRange::toString).collect(Collectors.joining(",")));
        valve.setRemoteIpHeader("X-Forwarded-For");
        valve.setProtocolHeader("X-Forwarded-Proto");
        log.info("Trusting the proxies {}", proxies);
        return factory -> factory.addEngineValves(valve);
    }
}
