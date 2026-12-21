package io.github.prottayray.guardian.server.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@IdClass(StageConnector.Key.class)
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class StageConnector {

    @Id
    private Long fromStageId;

    @Id
    private Long toStageId;

    private Long flowVersionId;

    public record Key(Long fromStageId, Long toStageId) implements Serializable {}
}
