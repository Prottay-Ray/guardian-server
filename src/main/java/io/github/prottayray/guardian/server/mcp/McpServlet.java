package io.github.prottayray.guardian.server.mcp;

import io.modelcontextprotocol.spec.HttpHeaders;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serial;
import java.util.List;
import lombok.extern.slf4j.Slf4j;

/*
 * Offers the tools in both forms of the protocol. Only the current one names the method in a header. Neither keeps a
 * session, so every instance of Guardian can answer every request.
 */
@Slf4j
public class McpServlet extends HttpServlet {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final String METHOD_HEADER = "Mcp-Method";

    private final transient HttpServlet current;
    private final transient HttpServlet earlier;

    public McpServlet(List<AgentTool<?>> tools, ToolRunner runner, ServerDescription server) {
        super();
        current = CurrentProtocol.serve(tools, runner, server);
        earlier = EarlierProtocol.serve(tools, runner, server);
    }

    @Override
    public void init(ServletConfig config) throws ServletException {
        super.init(config);
        current.init(config);
        earlier.init(config);
    }

    @Override
    protected void service(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (usesCurrentProtocol(request)) {
            current.service(request, response);
            return;
        }
        CleanErrorResponse answer = new CleanErrorResponse(response);
        earlier.service(request, answer);
        if (answer.send()) {
            log.warn("Rejected a broken message in the earlier protocol with status {}", answer.getStatus());
        }
    }

    @Override
    public void destroy() {
        current.destroy();
        earlier.destroy();
        super.destroy();
    }

    // Versions are dates. One that is not known yet is also answered with the versions that are.
    private static boolean usesCurrentProtocol(HttpServletRequest request) {
        String version = request.getHeader(HttpHeaders.PROTOCOL_VERSION);
        return request.getHeader(METHOD_HEADER) != null
                || version != null && CurrentProtocol.FIRST_VERSION.compareTo(version) <= 0;
    }
}
