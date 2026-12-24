package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.Project;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    @Query("""
            select p from Project p
            where :admin = true
              or exists (select 1 from ProjectMember m where m.projectId = p.id and m.userId = :userId)
            order by lower(p.name), p.id
            """)
    List<Project> findVisible(long userId, boolean admin);

    Optional<Project> findByNameIgnoreCase(String name);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p.id = :id")
    Optional<Project> findByIdForUpdate(long id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select p from Project p where p.id = :id")
    Optional<Project> findByIdForShare(long id);
}
