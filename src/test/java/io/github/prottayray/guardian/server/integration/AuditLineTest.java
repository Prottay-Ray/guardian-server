package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class AuditLineTest extends FlowIntegrationTest {

    // The same as in docs/operate/audit-log.md of guardian, where people search with it.
    private static final Pattern LINE =
            Pattern.compile("^[^ ]+ +INFO [0-9]+ --- (\\[[^]]*\\] )+guardian\\.audit +: (\\{.*\\})$");
    private static final JsonMapper JSON = JsonMapper.shared();

    private int start;

    @BeforeEach
    void ignoreWhatWasBefore(CapturedOutput output) {
        start = output.getAll().length();
    }

    @Test
    void whenSettingChanges_thenLineSaysWhichAndHow(CapturedOutput output) {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(version, STAGING, "team-a");
        long flowId = version.json().path("flowId").asLong();
        JsonNode setting = setting(flowId, STAGING, "team-a");
        change(flowId, setting, Map.of("enforcementMode", "ENFORCE"));

        JsonNode created = one(output, "SETTING_CREATED");
        JsonNode updated = one(output, "SETTING_UPDATED");

        assertThat(created.path("settingId").asLong())
                .isEqualTo(setting.path("id").asLong());
        assertThat(created.path("changes").toString())
                .contains("{\"field\":\"audienceIds\",\"before\":null,\"after\":\"team-a\"}");
        assertThat(updated.path("settingId")).isEqualTo(created.path("settingId"));
        assertThat(updated.path("objectId").asLong()).isEqualTo(flowId);
        assertThat(updated.path("environmentId").asLong()).isEqualTo(STAGING);
        assertThat(updated.path("version").asInt()).isEqualTo(1);
        assertThat(updated.path("publicationId").asLong()).isPositive();
        assertThat(updated.path("changes").toString())
                .isEqualTo("[{\"field\":\"enforcementMode\",\"before\":\"MONITOR\",\"after\":\"ENFORCE\"}]");
    }

    @Test
    void whenCredentialIsRevoked_thenLineHasTheSameAsTheEntry(CapturedOutput output) {
        String credentials = "/api/v1/services/" + serviceId + "/credentials";
        long credentialId = admin.post(credentials, IN_DEVELOPMENT)
                .json()
                .path("credentialId")
                .asLong();
        admin.post(credentials + "/" + credentialId + "/revoke", null);

        JsonNode line = one(output, "CREDENTIAL_REVOKED");
        JsonNode entry = admin.get("/api/v1/audit-events?action=CREDENTIAL_REVOKED")
                .json()
                .path("items")
                .get(0);

        assertThat(line.path("changes").get(0).path("before").asString()).isEqualTo(Long.toString(credentialId));
        assertThat(line.propertyNames())
                .contains("id", "at", "actorId", "address", "requestId", "objectId", "environmentId")
                .allSatisfy(field -> assertThat(line.path(field)).as(field).isEqualTo(entry.path(field)));
    }

    // Also after what a failed transaction leaves, such as a used ID.
    @Test
    void whenThingsHappen_thenThereIsOneLineForEachEntry(CapturedOutput output) {
        jdbc.sql("alter table project add constraint broken check (name <> 'Broken') not valid")
                .update();
        try {
            assertThat(admin.patch("/api/v1/projects/" + MAIN, Map.of("name", "Broken"))
                            .status())
                    .isGreaterThanOrEqualTo(400);
        } finally {
            jdbc.sql("alter table project drop constraint broken").update();
        }
        createProject("Payments");
        anonymous().login("nobody@guardian.test", "wrong-password");

        List<Long> written = lines(output).stream()
                .map(line -> line.path("id").asLong())
                .filter(id -> id > 0)
                .toList();
        List<Long> stored = jdbc.sql("select id from audit_event order by id")
                .query(Long.class)
                .list();

        assertThat(written).isNotEmpty().doesNotHaveDuplicates();
        assertThat(stored).endsWith(written.toArray(Long[]::new));
        assertThat(output.getAll().substring(start)).doesNotContain("\"after\":\"Broken\"");
    }

    private JsonNode one(CapturedOutput output, String action) {
        List<JsonNode> found = lines(output).stream()
                .filter(line -> action.equals(line.path("action").asString()))
                .toList();
        assertThat(found).hasSize(1);
        return found.get(0);
    }

    private List<JsonNode> lines(CapturedOutput output) {
        return output.getAll()
                .substring(start)
                .lines()
                .map(LINE::matcher)
                .filter(matcher -> matcher.matches())
                .map(matcher -> JSON.readTree(matcher.group(2)))
                .toList();
    }
}
