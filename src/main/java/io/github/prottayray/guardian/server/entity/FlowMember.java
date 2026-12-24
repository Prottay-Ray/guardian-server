package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import java.io.Serializable;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@IdClass(FlowMember.Key.class)
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class FlowMember extends Membership {

    @Id
    private Long flowId;

    public FlowMember(long flowId, long userId, AccessLevel accessLevel) {
        super(userId, accessLevel);
        this.flowId = flowId;
    }

    public record Key(Long flowId, Long userId) implements Serializable {}
}
