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

    public static final String PULL_FLOWS = """
            Returns the setting of each flow for the environment of the credential, and for the audience in \
            X-Audience-ID when it has its own. New runs use the published version from effectiveAt on, and \
            previousVersionId until then. Compare effectiveAt with deliveredAt, which come from the same clock.

            versionIds are the versions that a run can still use. They are random, so also after the database was \
            restored, no ID belongs to another version. A run ends at the latest 30 days after it started, \
            so a version is listed for 31 days after new runs stopped using it. Load each of them once.

            Send the ETag as If-None-Match to receive 304 when nothing changed. Time passing changes it only when a \
            version is no longer listed.""";

    public static final String PULL_VERSIONS = """
            Returns the versions with these IDs. A version never changes, so ask for it once. An ID that is not, or \
            no longer, among the versionIds of the caller is left out. Pull the settings again in that case. The stages of \
            other services come without the expressions that only their own service evaluates.""";

    public static final String REPORT_STATE = """
            Send it after a change of the settings or of the state, and otherwise every 5 minutes. It replaces the last \
            report of this instance, except for matchedStageKeys, which add up. After 15 minutes without a report, \
            the server knows nothing about the instance any more.
            Nothing in an application may wait for this request or fail with it. Never send a value of a request or \
            anything about a user. Versions and stages that the caller does not have are ignored.""";

    private ApiDocumentation() {}
}
