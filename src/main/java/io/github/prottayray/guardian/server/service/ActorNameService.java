package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.model.ActorName;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import java.util.Collection;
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

    public <T> ActorNames find(Collection<T> rows, Function<T, Stream<Long>> actorIds) {
        Set<Long> ids = rows.stream().flatMap(actorIds).filter(Objects::nonNull).collect(Collectors.toSet());
        log.debug("Looking up the names of {} users", ids.size());
        return new ActorNames(
                users.findNamesByIdIn(ids).stream().collect(Collectors.toMap(ActorName::id, ActorName::displayName)));
    }
}
