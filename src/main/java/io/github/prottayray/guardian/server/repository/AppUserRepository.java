package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.model.ActorName;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    @Query("select u from AppUser u where lower(u.email) = lower(:email)")
    Optional<AppUser> findByEmail(String email);

    boolean existsByEmergencyTrueAndStatusAndPasswordHashNotNull(UserStatus status);

    default boolean existsUsableInEmergency() {
        return existsByEmergencyTrueAndStatusAndPasswordHashNotNull(UserStatus.ACTIVE);
    }

    List<AppUser> findByRole(UserRole role);

    List<AppUser> findByIdGreaterThanOrderByIdAsc(long id, Limit limit);

    @Query("select u.id, u.displayName from AppUser u where u.id in :ids")
    List<ActorName> findNamesByIdIn(Collection<Long> ids);

    @Query("""
            select u from AppUser u
            where u.role = :role and u.status <> :excludedStatus
              and (locate(lower(:text), lower(u.displayName)) > 0 or locate(lower(:text), lower(u.email)) > 0)
            order by lower(u.displayName), u.id
            """)
    List<AppUser> search(String text, UserRole role, UserStatus excludedStatus, Limit limit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.id = :id")
    Optional<AppUser> findByIdForUpdate(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.role = :role and u.status = :status order by u.id")
    List<AppUser> findByRoleAndStatusForUpdate(UserRole role, UserStatus status);

    // A query keeps the login timestamp out of the administrative audit fields.
    @Modifying
    @Query("update AppUser u set u.lastLoginAt = :now where u.id = :id")
    void recordLogin(long id, Instant now);
}
