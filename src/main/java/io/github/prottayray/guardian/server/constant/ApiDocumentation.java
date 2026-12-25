package io.github.prottayray.guardian.server.constant;

public final class ApiDocumentation {

    public static final String SESSION = "session";
    public static final String SDK_SIGNATURE = "sdkSignature";
    public static final String SIGN_IN = "Sign-in";

    public static final String OVERVIEW = """
            The API of Guardian for the console and the SDK.

            The console signs in and sends the session cookie. Every request except GET also needs the value of the \
            cookie `XSRF-TOKEN` in the header `X-XSRF-TOKEN`. The SDK signs its requests instead.

            Errors are problem documents (RFC 9457). Tell them apart by `code`, not by their text. \
            Something the caller cannot see is answered with 404. Every response has an `X-Request-ID`.""";

    public static final String PULL_SUMMARY = "Pull the flow versions that involve the calling service";

    public static final String PULL_DESCRIPTION = """
            Returns every version that was ever published in the environment of the credential, for the whole \
            environment or for the audience in X-Audience-ID, and has a stage in the calling service. \
            flow.enabled, flow.enforcementMode and flow.publishedVersionId are the current setting for the caller. \
            New runs use the published version from flow.effectiveAt on, and flow.previousVersionId until then. \
            Compare effectiveAt with deliveredAt, which come from the same clock. \
            Send the snapshotId as If-None-Match on the first page to receive 304 when nothing changed. \
            A 409 SNAPSHOT_CHANGED means the configuration changed during the pull: restart without a cursor. \
            flow.publishedVersionId can name a version that is not listed, \
            when the newest version no longer includes the calling service.""";

    private ApiDocumentation() {}
}
