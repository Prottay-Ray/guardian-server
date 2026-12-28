package io.github.prottayray.guardian.server.model;

public record RequestUse(
        long settingId, long projectId, long serviceId, String requestMatcher, boolean sharesRequests) {}
