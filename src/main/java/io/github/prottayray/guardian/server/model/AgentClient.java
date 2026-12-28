package io.github.prottayray.guardian.server.model;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/*
 * A program that wants to act for a person. It chose its name itself. The host is where its description is, and null
 * when it only described itself.
 */
public record AgentClient(@Nullable String name, @Nullable String host, List<String> redirectUris) {

    // A program on the computer of the person takes any free port, so that one does not count there.
    public boolean canReturnTo(String address) {
        return redirectUris.contains(address)
                || isOnOwnComputer(address)
                        && redirectUris.stream()
                                .filter(AgentClient::isOnOwnComputer)
                                .anyMatch(registered -> withoutPort(registered).equals(withoutPort(address)));
    }

    public static boolean isOnOwnComputer(String address) {
        URI uri = parse(address);
        return uri != null && "http".equals(uri.getScheme()) && uri.getHost() != null && isOwnComputer(uri.getHost());
    }

    public static @Nullable URI parse(String address) {
        try {
            return new URI(address);
        } catch (URISyntaxException exception) {
            return null;
        }
    }

    private static boolean isOwnComputer(String host) {
        return "localhost".equals(host)
                || NetworkRange.parseAddress(host.replaceAll("[\\[\\]]", ""))
                        .filter(InetAddress::isLoopbackAddress)
                        .isPresent();
    }

    private static List<@Nullable String> withoutPort(String address) {
        URI uri = URI.create(address);
        return Arrays.asList(
                uri.getHost(), uri.getRawPath(), uri.getRawQuery(), uri.getRawUserInfo(), uri.getRawFragment());
    }
}
