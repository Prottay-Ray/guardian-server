package io.github.prottayray.guardian.server.filter;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.exception.AgentSignInException;
import io.github.prottayray.guardian.server.model.AgentClientMetadata;
import io.github.prottayray.guardian.server.service.AgentClientService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/*
 * Registration of programs (RFC 7591). The specification of MCP keeps it for programs that have no address with their
 * description, and for servers without access to the internet.
 */
@Slf4j
@RequiredArgsConstructor
public class AgentRegistrationFilter extends OncePerRequestFilter {

    private final AgentClientService clients;
    private final JsonMapper jsonMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !ApiPaths.AGENT_REGISTER.equals(request.getServletPath());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException {
        byte[] body = request.getInputStream().readNBytes(Limits.AGENT_REGISTRATION_BYTES + 1);
        AgentClientMetadata metadata = body.length > Limits.AGENT_REGISTRATION_BYTES ? null : read(body);
        if (metadata == null) {
            refuse(response, "invalid_client_metadata", "The description is too long or not valid JSON");
            return;
        }
        try {
            String clientId = clients.register(metadata);
            write(
                    response,
                    HttpServletResponse.SC_CREATED,
                    AgentClientMetadata.registered(clientId, clients.parse(clientId)));
        } catch (AgentSignInException exception) {
            refuse(
                    response,
                    "invalid_redirect_uri",
                    "Needs an address on the own computer, or one with https at a host in GUARDIAN_MCP_CLIENT_HOSTS");
        }
    }

    private @Nullable AgentClientMetadata read(byte[] body) {
        try {
            return jsonMapper.readValue(body, AgentClientMetadata.class);
        } catch (JacksonException exception) {
            log.debug("Cannot read a registration: {}", exception.getClass().getSimpleName());
            return null;
        }
    }

    private void refuse(HttpServletResponse response, String error, String description) throws IOException {
        log.warn("Refused to register a coding agent: {}", error);
        write(response, HttpServletResponse.SC_BAD_REQUEST, Map.of("error", error, "error_description", description));
    }

    private void write(HttpServletResponse response, int status, Object body) throws IOException {
        response.setStatus(status);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8);
        response.getWriter().write(jsonMapper.writeValueAsString(body));
    }
}
