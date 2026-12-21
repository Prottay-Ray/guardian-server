package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.ContextStoragePolicy;
import io.github.prottayray.guardian.server.enums.StageType;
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
    private StageType type;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private ContextStoragePolicy contextStoragePolicy;

    private Long ttlMs;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private List<String> contextWhitelist;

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
