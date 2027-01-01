package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.mcp.AgentTools;
import io.github.prottayray.guardian.server.mcp.McpServlet;
import io.github.prottayray.guardian.server.mcp.ServerDescription;
import io.github.prottayray.guardian.server.mcp.ToolRunner;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("guardian.mcp.enabled")
public class McpConfig {

    private static final String INSTRUCTIONS = "Guardian enforces the order of requests across backend services. Start "
            + "with find_flows. Read flow_guide before you write a flow, and use check_flow before you save it. You act "
            + "for a person and with less than their rights: you cannot change what runs in Production and other protected environments, manage people "
            + "or credentials, or delete anything. Ask the user to do that in the console.";

    @Bean
    ServletRegistrationBean<McpServlet> mcpServlet(
            AgentTools tools, ToolRunner runner, ObjectProvider<BuildProperties> build) {
        String version = build.stream()
                .map(BuildProperties::getVersion)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse("unknown");
        ServerDescription server = new ServerDescription("guardian", version, INSTRUCTIONS);
        return new ServletRegistrationBean<>(new McpServlet(tools.all(), runner, server), ApiPaths.MCP);
    }
}
