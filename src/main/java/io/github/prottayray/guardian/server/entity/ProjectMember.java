package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import java.io.Serializable;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@IdClass(ProjectMember.Key.class)
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class ProjectMember extends Membership {

    @Id
    private Long projectId;

    public ProjectMember(long projectId, long userId, AccessLevel accessLevel) {
        super(userId, accessLevel);
        this.projectId = projectId;
    }

    public record Key(Long projectId, Long userId) implements Serializable {}
}
