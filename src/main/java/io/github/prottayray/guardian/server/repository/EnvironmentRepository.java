package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.Environment;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface EnvironmentRepository extends JpaRepository<Environment, Long> {

    // PostgreSQL sorts an enum in the order of its declaration.
    List<Environment> findAllByOrderByTypeAscIdAsc();

    Optional<Environment> findByNameIgnoreCase(String name);

    boolean existsByIdAndStatus(long id, EntityStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Environment e where e.id = :id")
    Optional<Environment> findByIdForUpdate(long id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select e from Environment e where e.id = :id")
    Optional<Environment> findByIdForShare(long id);
}
