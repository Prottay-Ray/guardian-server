package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.model.AllowedNetwork;
import io.github.prottayray.guardian.server.model.NetworkRange;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Uses SQL because Hibernate does not know the type cidr.
@Slf4j
@Repository
@RequiredArgsConstructor
public class AllowedNetworkRepository {

    private final JdbcClient jdbc;

    public List<AllowedNetwork> find(ServiceEnvironment target) {
        List<AllowedNetwork> networks = jdbc.sql("""
                        select network::text, description from service_allowed_network
                        where service_id = ? and environment_id = ? order by network
                        """)
                .params(target.serviceId(), target.environmentId())
                .query((row, number) ->
                        new AllowedNetwork(NetworkRange.of(row.getString("network")), row.getString("description")))
                .list();
        log.debug("Found {} allowed networks of {}", networks.size(), target);
        return networks;
    }

    // Networks that stay keep who added them.
    @Transactional(propagation = Propagation.MANDATORY)
    public void replace(ServiceEnvironment target, List<AllowedNetwork> networks, long actorId) {
        String[] ranges =
                networks.stream().map(network -> network.range().toString()).toArray(String[]::new);
        jdbc.sql("""
                        delete from service_allowed_network
                        where service_id = ? and environment_id = ? and network <> all (?::cidr[])
                        """).params(target.serviceId(), target.environmentId(), ranges).update();
        networks.forEach(network -> jdbc.sql("""
                        insert into service_allowed_network
                          (service_id, environment_id, network, description, created_by)
                        values (?, ?, ?::cidr, ?, ?)
                        on conflict (service_id, environment_id, network) do update set description = excluded.description
                        """)
                .params(Arrays.asList(
                        target.serviceId(),
                        target.environmentId(),
                        network.range().toString(),
                        network.description(),
                        actorId))
                .update());
        log.debug("Stored {} allowed networks of {}", networks.size(), target);
    }
}
