package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

@TestPropertySource(properties = "guardian.network.trusted-proxies=127.0.0.1")
@ExtendWith(OutputCaptureExtension.class)
class AllowedNetworkTest extends FlowIntegrationTest {

    private static final String INSIDE = "10.1.2.3";
    private static final String OUTSIDE = "198.51.100.1";

    private String credentials;
    private SdkClient sdk;

    @BeforeEach
    void issueCredential() {
        credentials = "/api/v1/services/" + serviceId + "/credentials";
        sdk = new SdkClient(anonymous(), admin.post(credentials, IN_DEVELOPMENT));
    }

    @Test
    void whenListIsEmpty_thenEveryAddressIsAllowed() {
        assertThat(networks(DEVELOPMENT).path("networks")).isEmpty();
        assertThat(pullFrom(OUTSIDE).status()).isEqualTo(200);

        replace("10.0.0.0/8");
        assertThat(pullFrom(OUTSIDE).status()).isEqualTo(401);
        replace();
        assertThat(pullFrom(OUTSIDE).status()).isEqualTo(200);
    }

    @Test
    void whenNetworksAreSet_thenOnlyTheyAreAllowed() {
        assertThat(replace("10.0.0.0/8", "192.0.2.7", "2001:db8::/32").status()).isEqualTo(200);

        for (String address : List.of(INSIDE, "192.0.2.7", "2001:db8:1::5", "::ffff:10.1.2.3")) {
            assertThat(pullFrom(address).status()).as(address).isEqualTo(200);
        }
        for (String address : List.of(OUTSIDE, "192.0.2.8", "2001:db9::1", "10.1.2.3, 198.51.100.1", "unknown")) {
            assertThat(pullFrom(address).status()).as(address).isEqualTo(401);
        }
        assertThat(sdk.pull(null).status()).as("without the header").isEqualTo(401);
    }

    @Test
    void whenAddressIsNotAllowed_thenAnswerIsLikeAnyOtherAndLogHasTheReason(CapturedOutput output) {
        forgetRejections();
        replace("10.0.0.0/8");

        ApiClient.Response refused = pullFrom(OUTSIDE);
        ApiClient.Response unknown = sdk.pull(null, Map.of("X-Service-Name", "unknown"));

        assertThat(refused.json()).isEqualTo(unknown.json());
        assertThat(output).contains("Rejected SDK request from " + OUTSIDE + ": address in no allowed network of ");
    }

    @Test
    void whenAddressIsAllowed_thenSignatureStillCounts() {
        replace("10.0.0.0/8");

        assertThat(sdk.pull(null, Map.of("X-Forwarded-For", INSIDE, "X-Signature", "wrong"))
                        .status())
                .isEqualTo(401);
    }

    @Test
    void whenCredentialIsRotated_thenNetworksStay() {
        replace("10.0.0.0/8");
        sdk = new SdkClient(anonymous(), admin.post(credentials + "/rotate", IN_DEVELOPMENT));

        assertThat(pullFrom(INSIDE).status()).isEqualTo(200);
        assertThat(pullFrom(OUTSIDE).status()).isEqualTo(401);
    }

    @Test
    void whenNetworksAreSetInOneEnvironment_thenOthersStayOpen() {
        replace("10.0.0.0/8");
        sdk = new SdkClient(anonymous(), admin.post(credentials, Map.of("environmentId", STAGING)));

        assertThat(networks(STAGING).path("networks")).isEmpty();
        assertThat(pullFrom(OUTSIDE).status()).isEqualTo(200);
    }

    @Test
    void whenEntriesAreWrong_thenEachIsNamedAndNothingChanges() {
        replace("192.0.2.0/24");

        ApiClient.Response rejected =
                replace("10.0.0.0/8", "10.1.2.3/8", "10.1.0.0/16", "example.com", "10.0.0.0/8", "::ffff:10.2.0.0/112");

        assertThat(rejected.code()).isEqualTo("INVALID_REQUEST");
        JsonNode errors = rejected.json().path("errors");
        assertThat(errors.findValuesAsString("field"))
                .containsExactly(
                        "networks[1].network",
                        "networks[2].network",
                        "networks[3].network",
                        "networks[4].network",
                        "networks[5].network");
        assertThat(errors.findValuesAsString("message"))
                .containsExactly(
                        "10.1.2.3/8 is inside a range. Use 10.0.0.0/8 for the range or 10.1.2.3 for the address",
                        "10.1.0.0/16 and 10.0.0.0/8 overlap, so the smaller one has no effect",
                        "\"example.com\" is not an IP address",
                        "10.0.0.0/8 is in the list twice",
                        "10.2.0.0/16 and 10.0.0.0/8 overlap, so the smaller one has no effect");
        assertThat(networks(DEVELOPMENT).path("networks").findValuesAsString("network"))
                .containsExactly("192.0.2.0/24");
    }

    @Test
    void whenListIsReplaced_thenEntriesThatStayKeepTheirOrigin() {
        replace("10.0.0.0/8", "192.0.2.0/24");
        jdbc.sql("update service_allowed_network set created_at = now() - interval '1 day'")
                .update();

        replace("192.0.2.0/24", "2001:db8::/32");

        assertThat(networks(DEVELOPMENT).path("networks").findValuesAsString("network"))
                .containsExactly("192.0.2.0/24", "2001:db8::/32");
        assertThat(jdbc.sql("""
                        select network::text from service_allowed_network where created_at < now() - interval '1 hour'
                        """).query(String.class).list()).containsExactly("192.0.2.0/24");
    }

    @Test
    void whenListWasChangedMeanwhile_thenReplacingIsRejected() {
        String seen = networks(DEVELOPMENT).path("revision").asString();
        replace("10.0.0.0/8");

        assertThat(replace(seen, List.of("192.0.2.0/24")).code()).isEqualTo("STALE_EDIT");
        assertThat(networks(DEVELOPMENT).path("networks").findValuesAsString("description"))
                .containsExactly("Office");
    }

    @Test
    void whenPasswordWasConfirmedLongAgo_thenNetworksCannotChange() {
        forgetPasswordConfirmations();

        assertThat(replace("10.0.0.0/8").code()).isEqualTo("REAUTHENTICATION_REQUIRED");
    }

    @Test
    void whenServiceOrEnvironmentIsUnknown_thenListIsNotFound() {
        assertThat(admin.get(path(serviceId, 99)).status()).isEqualTo(404);
        assertThat(admin.get(path(99, DEVELOPMENT)).status()).isEqualTo(404);
    }

    @Test
    void whenDatabaseIsChangedDirectly_thenContradictionsAreRejected() {
        insert(DEVELOPMENT, "10.0.0.0/8");
        insert(DEVELOPMENT, "11.0.0.0/8");
        insert(STAGING, "10.1.0.0/16");

        for (String network : List.of("10.0.0.0/8", "10.1.0.0/16", "0.0.0.0/0", "::ffff:12.0.0.0/104", "12.0.0.1/8")) {
            assertThatThrownBy(() -> insert(DEVELOPMENT, network))
                    .as(network)
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    private void insert(long environmentId, String network) {
        jdbc.sql("""
                        insert into service_allowed_network (service_id, environment_id, network, created_by)
                        select ?, ?, ?::cidr, min(id) from app_user
                        """).params(serviceId, environmentId, network).update();
    }

    private ApiClient.Response pullFrom(String address) {
        return sdk.pull(null, Map.of("X-Forwarded-For", address));
    }

    private JsonNode networks(long environmentId) {
        ApiClient.Response response = admin.get(path(serviceId, environmentId));
        assertThat(response.status()).isEqualTo(200);
        return response.json();
    }

    private ApiClient.Response replace(String... networks) {
        return replace(networks(DEVELOPMENT).path("revision").asString(), List.of(networks));
    }

    private ApiClient.Response replace(String revision, List<String> networks) {
        List<Map<String, String>> entries = networks.stream()
                .map(network -> Map.of("network", network, "description", "Office"))
                .toList();
        return admin.put(path(serviceId, DEVELOPMENT), Map.of("revision", revision, "networks", entries));
    }

    private static String path(long service, long environmentId) {
        return "/api/v1/services/" + service + "/environments/" + environmentId + "/allowed-networks";
    }
}
