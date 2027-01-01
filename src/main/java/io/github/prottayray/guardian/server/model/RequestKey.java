package io.github.prottayray.guardian.server.model;

// Two stages with the same key get the same requests. Spaces around a matcher make no difference.
public record RequestKey(long serviceId, String matcher) {

    public RequestKey {
        matcher = matcher.strip();
    }

    // The stage needs a service and a matcher, which a draft can lack.
    public static RequestKey of(StageNode stage) {
        return new RequestKey(
                stage.requiredServiceId(), stage.requiredIdentifier().requiredMatcher());
    }

    public static RequestKey of(RequestUse use) {
        return new RequestKey(use.serviceId(), use.requestMatcher());
    }
}
