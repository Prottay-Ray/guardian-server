package io.github.prottayray.guardian.server.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// The order is the order of lists. Development and Production exist once and are fixed.
@Getter
@RequiredArgsConstructor
public enum EnvironmentType {
    DEVELOPMENT(AccessLevel.EDITOR),
    STAGING(AccessLevel.EDITOR),
    PRODUCTION(AccessLevel.MANAGER);

    private final AccessLevel publishingLevel;
}
