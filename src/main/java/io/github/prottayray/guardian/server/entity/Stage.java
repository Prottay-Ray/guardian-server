package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.StoragePolicy;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Stage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private UUID stageKey;
    private Long flowVersionId;
    private Long serviceId;
    private String name;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private @Nullable StoragePolicy storagePolicy;

    private @Nullable Long ttlMs;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private @Nullable List<String> contextKeys;

    @Column(name = "position_x")
    private double positionX;

    @Column(name = "position_y")
    private double positionY;

    @OneToOne(mappedBy = "stage", cascade = CascadeType.ALL)
    private StageIdentifier identifier;

    @OneToOne(mappedBy = "stage", cascade = CascadeType.ALL)
    private StageValidator validator;

    public void attach(StageIdentifier stageIdentifier) {
        identifier = stageIdentifier;
    }

    public void attach(StageValidator stageValidator) {
        validator = stageValidator;
    }
}
