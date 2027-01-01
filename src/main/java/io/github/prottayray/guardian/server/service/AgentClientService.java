package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.AgentSignInProblem;
import io.github.prottayray.guardian.server.exception.AgentSignInException;
import io.github.prottayray.guardian.server.model.AgentClient;
import io.github.prottayray.guardian.server.model.AgentClientMetadata;
import io.github.prottayray.guardian.server.properties.McpProperties;
import io.github.prottayray.guardian.server.util.Base64Url;
import io.github.prottayray.guardian.server.util.Texts;
import java.net.URI;
import java.util.List;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/*
 * Which programs can ask people to let them connect. Nothing is stored: the ID of a program that registers contains its
 * description, so strangers cannot fill the database. It proves nothing, and neither would a stored registration.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentClientService {

    private static final String WEB = "https";

    private final AgentClientDocumentService documents;
    private final McpProperties mcp;
    private final JsonMapper jsonMapper;

    public boolean readsDescriptions() {
        return !mcp.clientHosts().isEmpty();
    }

    public String register(AgentClientMetadata metadata) {
        AgentClient client = describe(metadata, null);
        log.debug("A coding agent registered itself");
        return encode(client);
    }

    public AgentClient find(String clientId) {
        return clientId.startsWith(WEB + ":") ? read(clientId) : decode(clientId);
    }

    public String encode(AgentClient client) {
        return Base64Url.encode(jsonMapper.writeValueAsBytes(client));
    }

    // The host is only ever set for a description that Guardian read there, not for one in an ID.
    private AgentClient decode(String clientId) {
        AgentClient claimed = parse(clientId);
        return describe(
                new AgentClientMetadata(clientId, claimed.name(), claimed.redirectUris(), null, null, null), null);
    }

    public AgentClient parse(String encoded) {
        try {
            AgentClient client = jsonMapper.readValue(Base64Url.decode(encoded), AgentClient.class);
            if (client != null) {
                return client;
            }
        } catch (IllegalArgumentException | JacksonException exception) {
            throw new AgentSignInException(AgentSignInProblem.CLIENT_UNKNOWN, exception);
        }
        throw new AgentSignInException(AgentSignInProblem.CLIENT_UNKNOWN);
    }

    private AgentClient read(String clientId) {
        URI address = parseWebAddress(clientId);
        if (!mcp.clientHosts().contains(address.getHost())) {
            log.warn("The host of a coding agent is not in GUARDIAN_MCP_CLIENT_HOSTS: {}", address.getHost());
            throw new AgentSignInException(AgentSignInProblem.CLIENT_NOT_ALLOWED);
        }
        AgentClientMetadata metadata = documents.read(address);
        String authentication = metadata.authenticationMethod();
        if (!clientId.equals(metadata.clientId())
                || authentication != null && !AgentClientMetadata.WITHOUT_SECRET.equals(authentication)) {
            throw new AgentSignInException(AgentSignInProblem.CLIENT_UNREADABLE);
        }
        return describe(metadata, address.getHost());
    }

    // Written in its normal form, so that one program has one ID.
    private static URI parseWebAddress(String clientId) {
        URI address = AgentClient.parse(clientId);
        if (address == null
                || !isPlain(address)
                || address.getPath().length() <= 1
                || !address.normalize().equals(address)) {
            throw new AgentSignInException(AgentSignInProblem.CLIENT_UNKNOWN);
        }
        return address;
    }

    // Addresses that are not allowed are left out, as RFC 7591 permits. Many programs register several.
    private AgentClient describe(AgentClientMetadata metadata, @Nullable String host) {
        List<? extends @Nullable String> addresses =
                metadata.redirectUris() == null ? List.of() : metadata.redirectUris();
        List<String> allowed = addresses.stream()
                .<String>flatMap(Stream::ofNullable)
                .filter(address -> address.length() <= Limits.AGENT_ADDRESS_LENGTH)
                .filter(this::canReturnTo)
                .distinct()
                .toList();
        if (allowed.isEmpty() || allowed.size() > Limits.ADDRESSES_PER_AGENT) {
            throw new AgentSignInException(AgentSignInProblem.REDIRECT_NOT_ALLOWED);
        }
        return new AgentClient(Texts.toVisibleLine(metadata.clientName(), Limits.NAME_LENGTH), host, allowed);
    }

    /*
     * Everybody can describe themselves as Claude Code. So a code only goes to the computer of the person who agrees,
     * or to a host that the deployment lists.
     */
    private boolean canReturnTo(String address) {
        URI uri = AgentClient.parse(address);
        if (uri == null || uri.getRawFragment() != null || uri.getRawUserInfo() != null) {
            return false;
        }
        return AgentClient.isOnOwnComputer(address)
                || isPlain(uri) && mcp.clientHosts().contains(uri.getHost());
    }

    // With https and the name of a host, and without anything that makes the address look like another one.
    private static boolean isPlain(URI address) {
        return WEB.equals(address.getScheme())
                && address.getHost() != null
                && address.getPort() < 0
                && address.getRawUserInfo() == null
                && address.getRawFragment() == null;
    }
}
