package io.github.prottayray.guardian.server.model;

// A stage of a flow that is on, by its setting and by what decides which requests it gets.
public record RequestUse(
        long settingId, long projectId, long serviceId, String requestMatcher, boolean sharesRequests) {}
