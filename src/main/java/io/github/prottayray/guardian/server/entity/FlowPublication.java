package io.github.prottayray.guardian.server.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FlowPublication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long flowId;
    private Long flowVersionId;
    private Long previousVersionId;
    private Long publishedBy;
    private Instant publishedAt;

    FlowPublication(long flowId, long flowVersionId, Long previousVersionId, long publishedBy, Instant publishedAt) {
        this.flowId = flowId;
        this.flowVersionId = flowVersionId;
        this.previousVersionId = previousVersionId;
        this.publishedBy = publishedBy;
        this.publishedAt = publishedAt;
    }
}
