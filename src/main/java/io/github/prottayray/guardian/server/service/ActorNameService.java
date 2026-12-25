package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.model.ActorName;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.repository.AgentTokenRepository;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActorNameService {

    private final AppUserRepository users;
    private final AgentTokenRepository agentTokens;

    public <T> ActorNames find(Collection<T> rows, Function<T, Stream<Long>> actorIds) {
        return find(rows, actorIds, row -> Stream.empty());
    }

    public <T> ActorNames find(
            Collection<T> rows, Function<T, Stream<Long>> actorIds, Function<T, Stream<Long>> agentTokenIds) {
        return new ActorNames(
                load(rows, actorIds, users::findNamesByIdIn), load(rows, agentTokenIds, agentTokens::findNamesByIdIn));
    }

    private <T> Map<Long, String> load(
            Collection<T> rows, Function<T, Stream<Long>> idsOf, Function<Collection<Long>, List<ActorName>> query) {
        Set<Long> ids = rows.stream().flatMap(idsOf).filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        log.debug("Looking up {} names", ids.size());
        return query.apply(ids).stream().collect(Collectors.toMap(ActorName::id, ActorName::displayName));
    }
}
