package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import java.net.URI;

// Where programs reach the MCP server and its sign-in. A proxy can have it below another path.
public record AgentAddresses(String server) {

    public String of(String path) {
        return server + path.substring(ApiPaths.MCP.length());
    }

    // RFC 9728 puts the well-known part between the host and the path.
    public String metadata() {
        URI address = URI.create(server);
        return address.getScheme() + "://" + address.getRawAuthority() + ApiPaths.PROTECTED_RESOURCE
                + address.getRawPath();
    }
}
