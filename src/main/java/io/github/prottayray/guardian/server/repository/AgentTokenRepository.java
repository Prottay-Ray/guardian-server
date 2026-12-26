package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.AgentToken;
import io.github.prottayray.guardian.server.model.ActorName;
import jakarta.persistence.LockModeType;
import java.net.InetAddress;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AgentTokenRepository extends JpaRepository<AgentToken, Long> {

    Optional<AgentToken> findByTokenHash(String tokenHash);

    // Two requests at the same time must not both renew a token.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AgentToken> findByRenewalRefreshFamilyHash(String refreshFamilyHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select t from AgentToken t where t.id = :id
            """)
    Optional<AgentToken> findLocked(long id);

    @Query("""
            select t from AgentToken t
            where (:userId is null or t.userId = :userId) and t.id < :beforeId
            order by t.id desc
            """)
    List<AgentToken> findPage(@Nullable Long userId, long beforeId, Limit limit);

    @Query("""
            select t.id, t.name from AgentToken t where t.id in :ids
            """)
    List<ActorName> findNamesByIdIn(Collection<Long> ids);

    // An agent sends many requests in a row, so not each of them is written.
    @Modifying
    @Query("""
            update AgentToken t set t.lastUsedAt = :now, t.lastUsedAddress = :address
            where t.id = :id
              and (t.lastUsedAt is null or t.lastUsedAt < :outdated or t.lastUsedAddress <> :address)
            """)
    void recordUse(long id, InetAddress address, Instant now, Instant outdated);
}
