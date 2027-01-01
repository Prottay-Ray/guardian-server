package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.service.AuditRetentionService;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.PasswordLinkClient;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;

@ExtendWith(OutputCaptureExtension.class)
class AuditLogTest extends FlowIntegrationTest {

    private static final String EVENTS = "/api/v1/audit-events";

    // Unsaved work, and what only answers a question.
    private static final Set<String> CHANGES_NOTHING_THAT_LASTS = Set.of(
            // The entry comes with the token.
            "approveAgentConnection",
            "denyAgentConnection",
            "openEditorSession",
            "importFlow",
            "replaceGraph",
            "validateGraph",
            "tryWorkingCopy",
            "tryVersion",
            "discardEditorSession",
            "endSsoSession",
            "reportInstanceState",
            "checkPasswordLink");
    // Each has a test of its own.
    private static final Set<AuditAction> NOT_PART_OF_THE_TOUR = Set.of(
            AuditAction.PASSWORD_LINK_REQUESTED,
            AuditAction.EMERGENCY_SIGNED_IN,
            AuditAction.USER_LINKED,
            AuditAction.SECRETS_RE_ENCRYPTED,
            AuditAction.SIGN_IN_FAILURES_OMITTED,
            AuditAction.AUDIT_EVENTS_REMOVED);
    private static final Set<String> AUDITED = Set.of(
            "changePassword",
            "requestPasswordLink",
            "setPassword",
            "confirmPassword",
            "createSetting",
            "updateSetting",
            "removeSetting",
            "startVersion",
            "cancelPublication",
            "setProjectMember",
            "removeProjectMember",
            "setFlowMember",
            "removeFlowMember",
            "saveDraft",
            "finalizeVersion",
            "deleteDraft",
            "createAgentToken",
            "revokeAgentToken",
            "createEnvironment",
            "updateEnvironment",
            "deleteEnvironment",
            "createCredential",
            "reEncryptSecrets",
            "rotateCredential",
            "revokeCredential",
            "createService",
            "updateService",
            "updateFlow",
            "createProject",
            "updateProject",
            "deleteProject",
            "assignServiceToProject",
            "removeServiceFromProject",
            "replaceAllowedNetworks",
            "inviteUser",
            "updateUser",
            "createPasswordLink");

    @Autowired
    private AuditRetentionService retention;

    @Test
    void whenEndpointIsAdded_thenSomebodyDecidesWhetherItIsAudited() {
        List<String> writing = StreamSupport.stream(
                        admin.get("/v3/api-docs").json().path("paths").spliterator(), false)
                .flatMap(path -> path.properties().stream())
                .filter(operation -> !"get".equals(operation.getKey()))
                .map(operation -> operation.getValue().path("operationId").asString())
                .filter(id -> !Set.of("login", "logout").contains(id))
                .toList();

        assertThat(writing)
                .containsExactlyInAnyOrderElementsOf(Stream.of(AUDITED, CHANGES_NOTHING_THAT_LASTS)
                        .flatMap(Set::stream)
                        .toList());
    }

    @Test
    void whenThingsHappen_thenEachLeavesItsEntry(CapturedOutput output) {
        changeAccounts();
        changeAgentTokens();
        changeServicesAndEnvironments();
        changeProjectsAndFlows();

        Set<String> found = events("").stream()
                .map(event -> event.path("action").asString())
                .collect(Collectors.toCollection(TreeSet::new));

        assertThat(found)
                .containsExactlyElementsOf(Stream.of(AuditAction.values())
                        .filter(action -> !NOT_PART_OF_THE_TOUR.contains(action))
                        .map(Enum::name)
                        .sorted()
                        .toList());
        String log = jdbc.sql("select string_agg(row_to_json(e)::text, ' ') from audit_event e")
                .query(String.class)
                .single();
        String lines = output.getAll()
                .lines()
                .filter(line -> line.contains(" guardian.audit "))
                .collect(Collectors.joining("\n"));
        assertThat(lines).contains(found);
        assertThat(log + lines)
                .doesNotContain(
                        "@guardian.test", PASSWORD, PasswordLinkClient.NEW_PASSWORD, "Secret text", "Asha", "secret");
    }

    @Test
    void whenChangeIsMade_thenEntrySaysWhoWhenWhatAndFromWhere() {
        long id = createProject("Payments");
        Instant before = Instant.now().minusSeconds(60);
        ApiClient.Response changed = admin.send(
                "PATCH",
                "/api/v1/projects/" + id,
                "{\"name\": \"Refunds\", \"description\": \"Secret text\"}",
                "application/json",
                Map.of("X-Request-ID", "audit-test-1"));
        assertThat(changed.status()).isEqualTo(200);

        JsonNode event = events("action=PROJECT_UPDATED").get(0);

        assertThat(event.path("actorType").asString()).isEqualTo("PERSON");
        assertThat(event.path("actorName").asString()).isEqualTo("admin@guardian.test");
        assertThat(event.path("address").asString()).isEqualTo("127.0.0.1");
        assertThat(event.path("requestId").asString()).isEqualTo("audit-test-1");
        assertThat(event.path("objectType").asString()).isEqualTo("PROJECT");
        assertThat(event.path("objectId").asLong()).isEqualTo(id);
        assertThat(event.path("objectName").asString()).isEqualTo("Refunds");
        assertThat(Instant.parse(event.path("at").asString())).isAfter(before);
        assertThat(event.path("changes").toString()).isEqualTo("""
                [{"field":"description","before":null,"after":null},\
                {"field":"name","before":"Payments","after":"Refunds"}]""");
    }

    @Test
    void whenNothingChanges_thenThereIsNoEntry() {
        long count = count("audit_event");

        admin.patch("/api/v1/projects/" + MAIN, Map.of("name", "Main"));
        assign(serviceId, MAIN);
        admin.patch("/api/v1/services/" + serviceId, Map.of("status", "ACTIVE"));

        assertThat(count("audit_event")).isEqualTo(count);
    }

    @Test
    void whenEntryCannotBeWritten_thenChangeIsNotMadeEither() {
        jdbc.sql("alter table audit_event add constraint broken check (action <> 'PROJECT_UPDATED') not valid")
                .update();
        try {
            assertThat(admin.patch("/api/v1/projects/" + MAIN, Map.of("name", "Other"))
                            .status())
                    .isGreaterThanOrEqualTo(400);
        } finally {
            jdbc.sql("alter table audit_event drop constraint broken").update();
        }

        assertThat(admin.get("/api/v1/projects/" + MAIN).json().path("name").asString())
                .isEqualTo("Main");
    }

    @Test
    void whenFlowIsPublished_thenEntryRefersToTheHistory() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(version);
        long flowId = version.json().path("flowId").asLong();
        switchOff(flowId);

        List<JsonNode> settings = events("objectType=FLOW&objectId=" + flowId + "&environmentId=" + DEVELOPMENT);

        assertThat(settings.stream().map(event -> event.path("action").asString()))
                .containsExactly("SETTING_UPDATED", "VERSION_STARTED", "SETTING_CREATED");
        assertThat(settings.get(0).path("changes").toString())
                .isEqualTo("[{\"field\":\"enabled\",\"before\":\"true\",\"after\":\"false\"}]");
        assertThat(settings.get(0).path("environmentName").asString()).isEqualTo("Development");
        assertThat(jdbc.sql("select count(*) from audit_event where publication_id is not null and changes <> '[]'")
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void whenSettingChanges_thenEntryHasTheNumbersOfTheVersions() {
        ApiClient.Response first = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        long flowId = first.json().path("flowId").asLong();
        ApiClient.Response second = finalizeNextVersion(flowId, BookingFlow.graph(serviceId));
        publish(first);
        publish(second);
        switchOff(flowId);
        JsonNode setting = setting(flowId, DEVELOPMENT);
        admin.post(
                settings(flowId, DEVELOPMENT) + "/" + setting.path("id").asLong() + "/remove",
                Map.of("revision", setting.path("revision").asLong()));

        List<JsonNode> entries = events("objectType=FLOW&environmentId=" + DEVELOPMENT);

        assertThat(entries).extracting(event -> event.path("version").asInt()).containsExactly(2, 2, 2, 2, 1, 1);
        assertThat(entries.get(3).path("changes").toString())
                .contains("{\"field\":\"version\",\"before\":\"1\",\"after\":\"2\"}");
        assertThat(entries.get(0).path("changes").toString())
                .contains("{\"field\":\"version\",\"before\":\"2\",\"after\":null}");
        assertThat(events("action=VERSION_FINALIZED"))
                .extracting(event -> event.path("version").asInt())
                .containsExactly(2, 1);
        assertThat(events("action=FLOW_CREATED").get(0).path("version").isNull())
                .isTrue();
    }

    @Test
    void whenThingIsDeleted_thenAllOfItsEntriesKeepItsLastName() {
        long projectId = createProject("Old name");
        admin.patch("/api/v1/projects/" + projectId, Map.of("name", "Last name"));
        admin.delete("/api/v1/projects/" + projectId);
        long environmentId = admin.post("/api/v1/environments", Map.of("name", "Preview"))
                .json()
                .path("id")
                .asLong();
        admin.delete("/api/v1/environments/" + environmentId);
        JsonNode draft = save(openNewFlow("Short-lived"), 0).json();
        long flowId = draft.path("flowId").asLong();
        admin.delete("/api/v1/flows/" + flowId + "/versions/" + draft.path("id").asLong());

        assertThat(events("action=PROJECT_CREATED,ENVIRONMENT_CREATED,FLOW_CREATED"))
                .hasSize(3)
                .allSatisfy(event ->
                        assertThat(event.path("objectDeleted").asBoolean()).isTrue());
        assertThat(events("action=SERVICE_CREATED,PROJECT_SERVICE_ADDED,SIGNED_IN,SIGN_IN_FAILED"))
                .hasSizeGreaterThan(2)
                .allSatisfy(event ->
                        assertThat(event.path("objectDeleted").asBoolean()).isFalse());
        assertThat(names("objectType=PROJECT&objectId=" + projectId))
                .hasSizeGreaterThan(2)
                .containsOnly("Last name");
        assertThat(names("objectType=ENVIRONMENT&objectId=" + environmentId))
                .hasSize(2)
                .containsOnly("Preview");
        assertThat(names("objectType=FLOW&objectId=" + flowId)).hasSize(4).containsOnly("Short-lived");
    }

    private List<String> names(String filter) {
        return events(filter).stream()
                .map(event -> event.path("objectName").asString(""))
                .toList();
    }

    @Test
    void whenFiltersAreSet_thenAllOfThemApply() {
        long userId = createUser("asha@guardian.test", "MEMBER");
        admin.put("/api/v1/projects/" + MAIN + "/members/" + userId, Map.of("accessLevel", "MANAGER"));
        ApiClient asha = signIn("asha@guardian.test");
        asha.patch("/api/v1/projects/" + MAIN, Map.of("name", "Changed"));

        assertThat(actions("actorId=" + userId)).containsExactly("PROJECT_UPDATED", "SIGNED_IN");
        assertThat(actions("affectedUserId=" + userId)).containsExactly("SIGNED_IN", "PROJECT_MEMBER_SET");
        assertThat(actions("action=PROJECT_UPDATED,PROJECT_MEMBER_SET"))
                .containsExactly("PROJECT_UPDATED", "PROJECT_MEMBER_SET");
        assertThat(actions("actorId=" + userId + "&action=PROJECT_MEMBER_SET")).isEmpty();
        assertThat(actions("actorType=AGENT")).isEmpty();
        assertThat(actions("actorType=PERSON&actorId=" + userId)).hasSize(2);
        assertThat(actions("actorId=" + userId + "&to=2020-01-01T00:00:00Z")).isEmpty();
        assertThat(actions("actorId=" + userId + "&from=2020-01-01T00:00:00Z")).hasSize(2);
        assertThat(admin.get(EVENTS + "?action=UNKNOWN").status()).isEqualTo(400);
        assertThat(admin.get(EVENTS + "?action=PROJECT_UPDATED,").status()).isEqualTo(400);
        assertThat(admin.get(EVENTS + "?from=yesterday").status()).isEqualTo(400);
    }

    @Test
    void whenResultsSpanPages_thenCursorContinues() {
        IntStream.range(0, 5).forEach(index -> createProject("Project " + index));
        List<Long> all = ids(events("action=PROJECT_CREATED"));

        JsonNode first = admin.get(EVENTS + "?action=PROJECT_CREATED&limit=3").json();
        JsonNode second = admin.get(EVENTS + "?action=PROJECT_CREATED&limit=3&cursor="
                        + first.path("nextCursor").asString())
                .json();

        List<Long> paged = new ArrayList<>(ids(first.path("items")));
        paged.addAll(ids(second.path("items")));
        assertThat(paged).isEqualTo(all).hasSize(5);
        assertThat(second.path("nextCursor").isNull()).isTrue();
    }

    @Test
    void whenSignInFails_thenAccountIsNamedButNotAnUnknownAddress() {
        long userId = createUser("asha@guardian.test", "MEMBER");
        anonymous().login("ASHA@guardian.test", "wrong-password");
        anonymous().login("my-secret-password", "asha@guardian.test");

        List<JsonNode> failures = events("action=SIGN_IN_FAILED");

        assertThat(failures).hasSize(2).allSatisfy(event -> {
            assertThat(event.path("actorType").asString()).isEqualTo("UNKNOWN");
            assertThat(event.path("actorId").isNull()).isTrue();
            assertThat(event.path("address").asString()).isEqualTo("127.0.0.1");
        });
        assertThat(failures.get(0).path("affectedUserId").isNull()).isTrue();
        assertThat(failures.get(1).path("affectedUserId").asLong()).isEqualTo(userId);
    }

    @Test
    void whenManySignInsFail_thenOnlySomeAreRecorded() {
        createUser("asha@guardian.test", "MEMBER");
        redis.opsForValue().set("AUTH:RATE:record-failed-login:ACCOUNT:unknown", "99");
        for (int attempt = 0; attempt < 5; attempt++) {
            anonymous().login("nobody" + attempt + "@guardian.test", "wrong-password");
        }
        anonymous().login("asha@guardian.test", "wrong-password");

        assertThat(actions("action=SIGN_IN_FAILED,SIGN_IN_FAILURES_OMITTED"))
                .containsExactly("SIGN_IN_FAILED", "SIGN_IN_FAILURES_OMITTED", "SIGN_IN_FAILED");
    }

    @Test
    void whenEntryExists_thenDatabaseRejectsEveryOtherChange() {
        for (String sql : List.of(
                "update audit_event set action = 'SIGNED_IN'", "delete from audit_event", "truncate audit_event")) {
            assertThatThrownBy(() -> jdbc.sql(sql).update()).hasMessageContaining("can only be added to");
        }
        assertThatThrownBy(() -> jdbc.sql("select remove_audit_events(now() - interval '29 days')")
                        .query(Long.class)
                        .single())
                .hasMessageContaining("last 30 days");
    }

    @Test
    void whenEntriesAreOld_thenTheyAreRemovedAndThatIsRecorded() {
        createProject("Old");
        jdbc.sql("alter table audit_event disable trigger user").update();
        jdbc.sql("update audit_event set at = at - interval '366 days'").update();
        jdbc.sql("alter table audit_event enable trigger user").update();
        createProject("New");

        retention.removeOldEvents();
        retention.removeOldEvents();

        assertThat(actions("")).containsExactly("AUDIT_EVENTS_REMOVED", "PROJECT_MEMBER_SET", "PROJECT_CREATED");
        JsonNode removal = events("objectType=AUDIT_LOG").get(0);
        assertThat(removal.path("actorType").asString()).isEqualTo("SYSTEM");
        assertThat(removal.path("systemPart").asString()).isEqualTo("SCHEDULE");
        assertThat(removal.path("changes").get(0).path("field").asString()).isEqualTo("entries");
        assertThatThrownBy(() -> jdbc.sql("delete from audit_event").update())
                .hasMessageContaining("can only be added to");
    }

    @Test
    void whenLaterReleaseLeftActions_thenLogWorksWithoutThem() {
        createProject("Payments");
        jdbc.sql("""
                        insert into audit_event (action, actor_type, object_type) values ('LATER_ACTION', 'SYSTEM', 'LATER')
                        """).update();

        assertThat(actions("")).startsWith("PROJECT_MEMBER_SET", "PROJECT_CREATED");
    }

    private void changeAccounts() {
        long userId = admin.post(
                        "/api/v1/users", Map.of("email", "asha@guardian.test", "displayName", "Asha", "role", "MEMBER"))
                .json()
                .path("id")
                .asLong();
        JsonNode link =
                admin.post("/api/v1/users/" + userId + "/password-link", null).json();
        assertThat(PasswordLinkClient.of(anonymous(), link).setPassword().status())
                .isEqualTo(204);
        admin.patch("/api/v1/users/" + userId, Map.of("displayName", "Asha B", "role", "ADMIN"));
        anonymous().login("asha@guardian.test", "wrong-password");
        ApiClient asha = anonymous();
        asha.login("asha@guardian.test", PasswordLinkClient.NEW_PASSWORD);
        asha.post("/api/v1/auth/reauthenticate", Map.of("password", "wrong-password"));
        asha.post(
                "/api/v1/auth/change-password",
                Map.of("currentPassword", PasswordLinkClient.NEW_PASSWORD, "newPassword", PASSWORD));
        signIn("asha@guardian.test").post("/api/v1/auth/logout", null);
        assertThat(String.join(" ", actions("actorId=" + userId)))
                .isEqualTo("SIGNED_OUT SIGNED_IN PASSWORD_CHANGED PASSWORD_CHECK_FAILED SIGNED_IN PASSWORD_SET");
    }

    private void changeAgentTokens() {
        long tokenId = createToken(admin, Map.of("name", "Claude Code"))
                .path("token")
                .path("id")
                .asLong();
        admin.post("/api/v1/agent-tokens/" + tokenId + "/revoke", null);
    }

    private void changeServicesAndEnvironments() {
        String service = "/api/v1/services/" + serviceId;
        admin.patch(service, Map.of("description", "Secret text"));
        ApiClient.Response issued = admin.post(service + "/credentials", IN_DEVELOPMENT);
        admin.post(service + "/credentials/rotate", IN_DEVELOPMENT);
        admin.post(
                service + "/credentials/" + issued.json().path("credentialId").asLong() + "/revoke", null);
        String networks = service + "/environments/" + DEVELOPMENT + "/allowed-networks";
        String revision = admin.get(networks).json().path("revision").asString();
        admin.put(
                networks,
                Map.of(
                        "revision",
                        revision,
                        "networks",
                        List.of(Map.of("network", "10.0.0.0/8", "description", "Secret text"))));
        String environment = "/api/v1/environments/"
                + admin.post("/api/v1/environments", Map.of("name", "QA"))
                        .json()
                        .path("id")
                        .asLong();
        admin.patch(environment, Map.of("name", "Quality"));
        admin.delete(environment);
    }

    private void changeProjectsAndFlows() {
        long userId = createUser("ravi@guardian.test", "MEMBER");
        long projectId = createProject("Payments");
        String project = "/api/v1/projects/" + projectId;
        admin.patch(project, Map.of("description", "Secret text"));
        admin.put(project + "/members/" + userId, Map.of("accessLevel", "EDITOR"));
        admin.delete(project + "/members/" + userId);
        assign(serviceId, projectId);
        admin.delete(project + "/services/" + serviceId);
        admin.delete(project);

        ApiClient.Response draft = save(openNewFlow("Draft"), 0);
        admin.delete("/api/v1/flows/" + draft.json().path("flowId").asLong() + "/versions/"
                + draft.json().path("id").asLong());

        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        long flowId = version.json().path("flowId").asLong();
        String flow = "/api/v1/flows/" + flowId;
        admin.put(flow + "/members/" + userId, Map.of("accessLevel", "EDITOR"));
        admin.delete(flow + "/members/" + userId);
        publish(version);
        switchOff(flowId);
        JsonNode setting = setting(flowId, DEVELOPMENT);
        admin.post(
                settings(flowId, DEVELOPMENT) + "/" + setting.path("id").asLong() + "/remove",
                Map.of("revision", setting.path("revision").asLong(), "comment", "Secret text"));
        admin.patch(flow, Map.of("status", "ARCHIVED"));
        startAndCancel();
    }

    // While a server does not know which instances there are, nothing starts by itself.
    private void startAndCancel() {
        listenSince(Instant.now());
        ApiClient.Response version = finalizeNewFlow("Waiting", BookingFlow.graph(serviceId));
        long flowId = version.json().path("flowId").asLong();
        publish(version);
        publish(version, STAGING);
        finishWaiting(flowId, DEVELOPMENT, "start");
        finishWaiting(flowId, STAGING, "cancel");
    }

    private void finishWaiting(long flowId, long environmentId, String action) {
        JsonNode setting = setting(flowId, environmentId);
        assertThat(admin.post(
                                settings(flowId, environmentId) + "/"
                                        + setting.path("id").asLong() + "/" + action,
                                Map.of("revision", setting.path("revision").asLong()))
                        .status())
                .isEqualTo(200);
    }

    private List<String> actions(String filter) {
        return events(filter).stream()
                .map(event -> event.path("action").asString())
                .toList();
    }

    private List<JsonNode> events(String filter) {
        ApiClient.Response response = admin.get(EVENTS + "?limit=100&" + filter);
        assertThat(response.status()).as(response.json().toString()).isEqualTo(200);
        return StreamSupport.stream(response.json().path("items").spliterator(), false)
                .toList();
    }

    private static List<Long> ids(Iterable<JsonNode> events) {
        return StreamSupport.stream(events.spliterator(), false)
                .map(event -> event.path("id").asLong())
                .toList();
    }
}
