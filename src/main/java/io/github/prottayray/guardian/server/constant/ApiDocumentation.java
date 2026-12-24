package io.github.prottayray.guardian.server.constant;

public final class ApiDocumentation {

    public static final String PULL_SUMMARY = "Pull the flow versions that involve the calling service";

    public static final String PULL_DESCRIPTION = """
            Returns every version that was ever published in the environment of the credential, for the whole \
            environment or for the audience in X-Audience-ID, and has a stage in the calling service. \
            flow.enabled, flow.enforcementMode and flow.publishedVersionId are the current setting for the caller. \
            Send the snapshotId as If-None-Match on the first page to receive 304 when nothing changed. \
            A 409 SNAPSHOT_CHANGED means the configuration changed during the pull: restart without a cursor. \
            flow.publishedVersionId can name a version that is not listed, \
            when the newest version no longer includes the calling service.""";

    private ApiDocumentation() {}
}
