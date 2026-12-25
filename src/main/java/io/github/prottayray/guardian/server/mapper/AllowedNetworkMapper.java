package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.AllowedNetwork;
import io.github.prottayray.guardian.server.model.NetworkRange;
import io.github.prottayray.guardian.server.requestdto.AllowedNetworkRequest;
import io.github.prottayray.guardian.server.responsedto.AllowedNetworkListResponse;
import io.github.prottayray.guardian.server.responsedto.AllowedNetworkResponse;
import io.github.prottayray.guardian.server.util.Hashing;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class AllowedNetworkMapper {

    private AllowedNetworkMapper() {}

    public static AllowedNetworkListResponse toResponse(List<AllowedNetwork> networks) {
        return new AllowedNetworkListResponse(
                revisionOf(networks),
                networks.stream()
                        .map(network ->
                                new AllowedNetworkResponse(network.range().toString(), network.description()))
                        .toList());
    }

    public static String revisionOf(List<AllowedNetwork> networks) {
        return Hashing.sha256Hex(networks.toString());
    }

    // Names every entry that is wrong, not only the first.
    public static List<AllowedNetwork> toNetworks(List<AllowedNetworkRequest> requests) {
        List<AllowedNetwork> networks = new ArrayList<>();
        List<Map<String, String>> errors = new ArrayList<>();
        for (int index = 0; index < requests.size(); index++) {
            AllowedNetworkRequest request = requests.get(index);
            try {
                NetworkRange range = NetworkRange.of(request.network().strip());
                requireNoOverlap(range, networks);
                networks.add(new AllowedNetwork(range, request.description()));
            } catch (IllegalArgumentException exception) {
                errors.add(Map.of("field", "networks[%d].network".formatted(index), "message", exception.getMessage()));
            }
        }
        if (!errors.isEmpty()) {
            throw new ApiException(
                    ErrorCode.INVALID_REQUEST, "Some of the networks are not valid", Map.of("errors", errors));
        }
        return networks;
    }

    private static void requireNoOverlap(NetworkRange range, List<AllowedNetwork> others) {
        others.stream()
                .map(AllowedNetwork::range)
                .filter(range::overlaps)
                .findFirst()
                .ifPresent(other -> {
                    throw new IllegalArgumentException(
                            other.equals(range)
                                    ? range + " is in the list twice"
                                    : "%s and %s overlap, so the smaller one has no effect".formatted(range, other));
                });
    }
}
