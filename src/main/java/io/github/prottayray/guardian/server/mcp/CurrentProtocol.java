package io.github.prottayray.guardian.server.mcp;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.util.SecureRandomBytes;
import io.modelcontextprotocol.modern.McpSchema;
import io.modelcontextprotocol.modern.server.HmacRequestStateCodec;
import io.modelcontextprotocol.modern.server.McpRequestContext;
import io.modelcontextprotocol.modern.server.McpServer;
import io.modelcontextprotocol.modern.server.McpSyncResponse;
import io.modelcontextprotocol.modern.server.RequestStateCodec;
import io.modelcontextprotocol.modern.server.feature.McpSyncTool;
import io.modelcontextprotocol.modern.server.feature.McpSyncToolRepository;
import io.modelcontextprotocol.modern.server.feature.ToolsFeature;
import io.modelcontextprotocol.modern.server.feature.ToolsPage;
import io.modelcontextprotocol.modern.server.transport.HttpServletMcpTransport;
import jakarta.servlet.http.HttpServlet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

// The tools in the protocol from July 2026, where every request stands for itself.
final class CurrentProtocol {

    static final String FIRST_VERSION = McpSchema.LATEST_PROTOCOL_VERSION;

    private static final int KEY_BYTES = 32;

    private CurrentProtocol() {}

    static HttpServlet serve(List<AgentTool<?>> tools, ToolRunner runner, ServerDescription server) {
        McpServer mcp = McpServer.builder()
                .serverInfo(McpSchema.Implementation.builder(server.name(), server.version())
                        .build())
                .instructions(server.instructions())
                .requestStateCodec(stateOfNobody())
                .feature(ToolsFeature.ofSync(new FixedTools(
                        tools.stream().map(tool -> adapt(tool, runner)).toList())))
                .build();
        return HttpServletMcpTransport.builder(mcp)
                .endpoint(ApiPaths.MCP)
                .maxRequestSize(Limits.MCP_BODY_BYTES)
                .build();
    }

    /*
     * Agents would send this state back when a tool asks them something in between, which none does. So it does not
     * matter that every instance has a key of its own. Without a key, the library warns about it at every start.
     */
    private static RequestStateCodec stateOfNobody() {
        return HmacRequestStateCodec.builder()
                .key(SecureRandomBytes.generate(KEY_BYTES))
                .build();
    }

    private static McpSyncTool adapt(AgentTool<?> tool, ToolRunner runner) {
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
        return McpSyncTool.of(description, (context, request) -> {
            Map<String, Object> arguments = request.arguments() == null ? Map.of() : request.arguments();
            ToolAnswer answer = runner.run(tool, arguments);
            return McpSyncResponse.result(McpSchema.CallToolResult.builder()
                    .addContent(McpSchema.TextContent.builder(answer.text()).build())
                    .isError(answer.failed())
                    .build());
        });
    }

    private static final class FixedTools implements McpSyncToolRepository {

        private final List<McpSyncTool> all;
        private final Map<String, McpSyncTool> byName;

        FixedTools(List<McpSyncTool> all) {
            this.all = all;
            byName = all.stream()
                    .collect(Collectors.toMap(tool -> tool.definition().name(), Function.identity()));
        }

        @Override
        public ToolsPage list(McpRequestContext context, @Nullable String cursor) {
            return ToolsPage.of(all.stream().map(McpSyncTool::definition).toList());
        }

        @Override
        public @Nullable McpSyncTool find(McpRequestContext context, String name) {
            return byName.get(name);
        }
    }
}
