package io.github.prottayray.guardian.server.mcp;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/*
 * The library answers a broken message in the earlier protocol with its own exception: a stack trace, or a message that
 * names classes. So its answers are kept here first, and such an error is replaced by one that only says what the agent
 * did wrong.
 */
final class CleanErrorResponse extends HttpServletResponseWrapper {

    // The codes are from JSON-RPC.
    private static final int INVALID_REQUEST = -32_600;
    private static final int INVALID_PARAMS = -32_602;
    private static final int INTERNAL_ERROR = -32_603;
    // A quotation mark inside of a text is escaped, so this only finds an error of the protocol.
    private static final String ERROR_FIELD = "\"error\":{";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final StringWriter body = new StringWriter();
    private final PrintWriter writer = new PrintWriter(body);

    CleanErrorResponse(HttpServletResponse response) {
        super(response);
    }

    @Override
    public PrintWriter getWriter() {
        return writer;
    }

    @Override
    public void flushBuffer() {
        writer.flush();
    }

    // Sends the answer. Returns whether it is an error of the protocol.
    boolean send() throws IOException {
        // An error without a body is already on its way.
        if (isCommitted()) {
            return getStatus() >= SC_BAD_REQUEST;
        }
        String answer = body.toString();
        String error = getStatus() >= SC_BAD_REQUEST ? replaceRefusal() : replaceInternalError(answer);
        getResponse().getWriter().write(error == null ? answer : error);
        return error != null;
    }

    private String replaceRefusal() {
        if (getStatus() < SC_INTERNAL_SERVER_ERROR) {
            return error(
                    null,
                    INVALID_REQUEST,
                    "Send one JSON-RPC message, and accept both application/json and text/event-stream");
        }
        setStatus(SC_BAD_REQUEST);
        return invalidParams(null);
    }

    private static @Nullable String replaceInternalError(String answer) {
        if (!answer.contains(ERROR_FIELD)) {
            return null;
        }
        JsonNode message = JSON.readTree(answer);
        return message.path("error").path("code").asInt() == INTERNAL_ERROR ? invalidParams(message.get("id")) : null;
    }

    // The tools answer all of their failures themselves, so what the library cannot handle are the parameters.
    private static String invalidParams(@Nullable JsonNode id) {
        return error(id, INVALID_PARAMS, "The parameters of the method are not valid");
    }

    private static String error(@Nullable JsonNode id, int code, String text) {
        ObjectNode message = JSON.createObjectNode().put("jsonrpc", "2.0");
        message.set("id", id);
        message.putObject("error").put("code", code).put("message", text);
        return JSON.writeValueAsString(message);
    }
}
