package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.AppUser;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

// What only single sign-on needs.
public interface LinkedUserRepository extends Repository<AppUser, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.link.issuer = :issuer and u.link.subject = :subject")
    Optional<AppUser> findBySubjectForUpdate(String issuer, String subject);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where lower(u.email) = lower(:email)")
    Optional<AppUser> findByEmailForUpdate(String email);

    // Unlike a change by an administrator, this keeps the sessions of the person.
    @Modifying
    @Query("update AppUser u set u.email = :email where u.id = :id")
    void changeEmail(long id, String email);
}
