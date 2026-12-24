package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AppUser extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String email;
    private String displayName;
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private UserRole role;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private UserStatus status;

    private long authenticationVersion;
    private Instant lastLoginAt;

    protected AppUser(String email, String displayName, UserRole role, UserStatus status) {
        super();
        this.email = email;
        this.displayName = displayName;
        this.role = role;
        this.status = status;
    }

    public static AppUser invited(String email, String displayName, UserRole role) {
        return new AppUser(email, displayName, role, UserStatus.INVITED);
    }

    public static AppUser activeAdmin(String email, String displayName, String passwordHash) {
        AppUser admin = new AppUser(email, displayName, UserRole.ADMIN, UserStatus.ACTIVE);
        admin.passwordHash = passwordHash;
        return admin;
    }

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }

    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }

    public boolean hasPassword() {
        return passwordHash != null;
    }

    public void rename(String newDisplayName) {
        displayName = newDisplayName;
    }

    // Every change to the login identity or permissions ends the user's existing sessions.
    public void changeAccess(String newEmail, UserRole newRole, UserStatus newStatus) {
        if (!newEmail.equals(email) || newRole != role || newStatus != status) {
            email = newEmail;
            role = newRole;
            status = newStatus;
            invalidateSessions();
        }
    }

    public void changePassword(String newPasswordHash) {
        passwordHash = newPasswordHash;
        invalidateSessions();
    }

    public void activateWithPassword(String newPasswordHash) {
        status = UserStatus.ACTIVE;
        changePassword(newPasswordHash);
    }

    private void invalidateSessions() {
        authenticationVersion++;
    }
}
