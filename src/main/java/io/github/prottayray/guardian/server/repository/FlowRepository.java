package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.Flow;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface FlowRepository extends JpaRepository<Flow, Long> {

    List<Flow> findByIdGreaterThanOrderByIdAsc(long id, Limit limit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Flow f where f.id = :id")
    Optional<Flow> findByIdForUpdate(long id);
}
