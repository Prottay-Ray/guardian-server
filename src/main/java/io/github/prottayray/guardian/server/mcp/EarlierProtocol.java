package io.github.prottayray.guardian.server.mcp;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.constant.Limits;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import io.modelcontextprotocol.server.transport.HttpServletStatelessServerTransport;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.servlet.http.HttpServlet;
import java.util.List;
import java.util.Map;

// The same tools in the protocol until November 2025, which begins with a handshake. Many agents still use it.
final class EarlierProtocol {

    private EarlierProtocol() {}

    static HttpServlet serve(List<AgentTool<?>> tools, ToolRunner runner, ServerDescription server) {
        HttpServletStatelessServerTransport transport = HttpServletStatelessServerTransport.builder()
                .messageEndpoint(ApiPaths.MCP)
                .maxRequestSize(Limits.MCP_BODY_BYTES)
                .build();
        // The sign-in of the agent belongs to the thread of the request, so the tools have to run on it.
        McpServer.sync(transport)
                .immediateExecution(true)
                .serverInfo(server.name(), server.version())
                .instructions(server.instructions())
                .capabilities(
                        McpSchema.ServerCapabilities.builder().tools(false).build())
                .tools(tools.stream().map(tool -> adapt(tool, runner)).toList())
                .build();
        return transport;
    }

    private static McpStatelessServerFeatures.SyncToolSpecification adapt(AgentTool<?> tool, ToolRunner runner) {
        ToolDefinition definition = tool.definition();
        McpSchema.ToolAnnotations annotations = McpSchema.ToolAnnotations.builder()
                .readOnlyHint(definition.readOnly())
                .destructiveHint(false)
                .openWorldHint(false)
                .build();
        McpSchema.Tool description = McpSchema.Tool.builder(tool.name(), definition.inputSchema())
                .title(definition.title())
                .description(definition.description())
                .annotations(annotations)
                .build();
        return new McpStatelessServerFeatures.SyncToolSpecification(description, (context, request) -> {
            Map<String, Object> arguments = request.arguments() == null ? Map.of() : request.arguments();
            ToolAnswer answer = runner.run(tool, arguments);
            return McpSchema.CallToolResult.builder()
                    .addTextContent(answer.text())
                    .isError(answer.failed())
                    .build();
        });
    }
}
