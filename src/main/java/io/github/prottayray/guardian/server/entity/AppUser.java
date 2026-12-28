package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.model.UserAccess;
import jakarta.persistence.Embedded;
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
import org.jspecify.annotations.Nullable;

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

    @Embedded
    private ProviderLink link;

    private boolean emergency;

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

    public static AppUser linked(String email, String displayName, ProviderLink link) {
        AppUser user = new AppUser(email, displayName, UserRole.MEMBER, UserStatus.ACTIVE);
        user.link = link;
        return user;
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

    public boolean isLinked() {
        return link != null;
    }

    // Can sign in when the identity provider is down.
    public boolean isUsableInEmergency() {
        return emergency && isActive() && hasPassword();
    }

    // The password goes, because the provider decides from now on whether the person can sign in.
    public void linkTo(ProviderLink newLink) {
        activate(newLink, null);
    }

    // Whoever has the old address can no longer use a link that was sent to it.
    public void changeProfile(String newEmail, String newDisplayName) {
        if (!newEmail.equals(email)) {
            authenticationVersion++;
        }
        email = newEmail;
        displayName = newDisplayName;
    }

    public UserAccess getAccess() {
        return new UserAccess(role, status, emergency);
    }

    // Every change to the permissions ends the user's existing sessions. Only a new emergency account keeps them.
    public void changeAccess(UserAccess access) {
        if (access.role() != role || access.status() != status || emergency && !access.emergency()) {
            authenticationVersion++;
        }
        role = access.role();
        status = access.status();
        emergency = access.emergency();
    }

    public void changePassword(String newPasswordHash) {
        passwordHash = newPasswordHash;
        authenticationVersion++;
    }

    public void activateWithPassword(String newPasswordHash) {
        activate(null, newPasswordHash);
    }

    private void activate(@Nullable ProviderLink newLink, @Nullable String newPasswordHash) {
        status = UserStatus.ACTIVE;
        link = newLink;
        passwordHash = newPasswordHash;
        authenticationVersion++;
    }
}
