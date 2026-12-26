package io.github.prottayray.guardian.server.filter;

import io.github.prottayray.guardian.server.constant.AgentScopes;
import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.AgentAddresses;
import io.github.prottayray.guardian.server.model.AgentClientMetadata;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

// Tells programs how to connect: RFC 9728 for the MCP server, and RFC 8414 for the sign-in. Both are this server.
@Slf4j
@RequiredArgsConstructor
public class AgentMetadataFilter extends OncePerRequestFilter {

    private static final List<String> SCOPES = List.of(AgentScopes.READ, AgentScopes.WRITE);
    private static final List<String> WITHOUT_SECRET = List.of(AgentClientMetadata.WITHOUT_SECRET);

    private final AgentAddresses addresses;
    private final boolean readsDescriptions;
    private final JsonMapper jsonMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getServletPath();
        if (path.startsWith(ApiPaths.PROTECTED_RESOURCE)) {
            write(response, describeResource());
        } else if (path.startsWith(ApiPaths.AUTHORIZATION_SERVER)) {
            write(response, describeSignIn());
        } else {
            chain.doFilter(request, response);
        }
    }

    private Map<String, Object> describeResource() {
        return Map.of(
                "resource",
                addresses.server(),
                "resource_name",
                "Guardian",
                "authorization_servers",
                List.of(addresses.server()),
                "scopes_supported",
                SCOPES,
                "bearer_methods_supported",
                List.of("header"));
    }

    private Map<String, Object> describeSignIn() {
        return Map.ofEntries(
                Map.entry("issuer", addresses.server()),
                Map.entry("authorization_endpoint", addresses.of(ApiPaths.AGENT_AUTHORIZE)),
                Map.entry("token_endpoint", addresses.of(ApiPaths.AGENT_TOKEN)),
                Map.entry("revocation_endpoint", addresses.of(ApiPaths.AGENT_REVOKE)),
                Map.entry("registration_endpoint", addresses.of(ApiPaths.AGENT_REGISTER)),
                Map.entry("scopes_supported", SCOPES),
                Map.entry("response_types_supported", List.of("code")),
                Map.entry("response_modes_supported", List.of("query")),
                Map.entry("grant_types_supported", List.of("authorization_code", "refresh_token")),
                Map.entry("token_endpoint_auth_methods_supported", WITHOUT_SECRET),
                Map.entry("revocation_endpoint_auth_methods_supported", WITHOUT_SECRET),
                Map.entry("code_challenge_methods_supported", List.of("S256")),
                Map.entry("authorization_response_iss_parameter_supported", true),
                Map.entry("client_id_metadata_document_supported", readsDescriptions));
    }

    private void write(HttpServletResponse response, Map<String, Object> document) throws IOException {
        log.debug("Described the sign-in of coding agents");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8);
        response.getWriter().write(jsonMapper.writeValueAsString(document));
    }
}
