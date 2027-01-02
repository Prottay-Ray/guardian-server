package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class MembershipTest extends FlowIntegrationTest {

    private static final String FLOWS = "/api/v1/flows";
    private static final String MAIN_MEMBERS = "/api/v1/projects/" + MAIN + "/members";

    private ApiClient.Response version;
    private long flowId;
    private String flow;

    @BeforeEach
    void createFlows() {
        version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        flowId = version.json().path("flowId").asLong();
        flow = FLOWS + "/" + flowId;
        save(openNewFlow("Refund"), 0);
    }

    @Test
    void whenMemberOnlyHasAccessToFlow_thenTheRestOfTheProjectStaysHidden() {
        ApiClient asha = signedInAs("MEMBER");
        grantFlow(idOf(asha), "EDITOR");

        JsonNode found = asha.get(FLOWS + "?sharedWithMe=true").json().path("items");
        assertThat(found.size()).isEqualTo(1);
        assertThat(found.get(0).path("name").asString()).isEqualTo("Booking");
        assertThat(found.get(0).path("project").path("name").asString()).isEqualTo("Main");
        assertThat(found.get(0).path("accessLevel").asString()).isEqualTo("EDITOR");
        assertThat(asha.get(FLOWS).json().path("items")).isEqualTo(found);
        assertThat(asha.get("/api/v1/projects").json().path("items").isEmpty()).isTrue();
        assertThat(asha.get("/api/v1/projects/" + MAIN).status()).isEqualTo(404);

        assertThat(asha.get("/api/v1/services?projectId=" + MAIN)
                        .json()
                        .path("items")
                        .size())
                .isEqualTo(1);
        assertThat(asha.post("/api/v1/editor-sessions", Map.of("flowId", flowId))
                        .status())
                .isEqualTo(201);
        assertThat(asha.post("/api/v1/editor-sessions", Map.of("name", "Mine", "projectId", MAIN))
                        .status())
                .isEqualTo(404);
        assertThat(publishAs(asha, STAGING)).isEqualTo(201);
        assertThat(publishAs(asha, PRODUCTION)).isEqualTo(403);
    }

    @Test
    void whenAccessIsListed_thenEveryoneIsThereWithItsSource() {
        long both = idOf(signedInAs("VIEWER"));
        grantFlow(both, "MANAGER");
        long flowOnly = createUser("flow-only@guardian.test", "MEMBER");
        grantFlow(flowOnly, "EDITOR");
        long left = createUser("left@guardian.test", "MEMBER");
        addToProject(MAIN, left, "EDITOR");
        admin.patch("/api/v1/users/" + left, Map.of("status", "INACTIVE"));
        createUser("nobody@guardian.test", "MEMBER");

        assertThat(accessOf(flow))
                .containsExactly(
                        "admin@guardian.test MANAGER [ADMINISTRATOR MANAGER]",
                        "flow-only@guardian.test EDITOR [FLOW EDITOR]",
                        "viewer@guardian.test MANAGER [PROJECT VIEWER, FLOW MANAGER]");
        assertThat(accessOf("/api/v1/projects/" + MAIN))
                .containsExactly(
                        "admin@guardian.test MANAGER [ADMINISTRATOR MANAGER]",
                        "viewer@guardian.test VIEWER [PROJECT VIEWER]");
    }

    @Test
    void whenPersonHasTwoLevels_thenTheHigherOneCounts() {
        ApiClient viewer = signedInAs("VIEWER");
        ApiClient manager = signedInAs("MANAGER");
        grantFlow(idOf(viewer), "EDITOR");
        grantFlow(idOf(manager), "VIEWER");

        assertThat(viewer.get(flow).json().path("accessLevel").asString()).isEqualTo("EDITOR");
        assertThat(manager.get(flow).json().path("accessLevel").asString()).isEqualTo("MANAGER");
        assertThat(viewer.get(FLOWS + "?sharedWithMe=true").json().path("items").isEmpty())
                .isTrue();

        assertThat(admin.delete(MAIN_MEMBERS + "/" + idOf(viewer)).status()).isEqualTo(204);
        assertThat(viewer.get(flow).json().path("accessLevel").asString()).isEqualTo("EDITOR");
        assertThat(viewer.get(FLOWS).json().path("items").size()).isEqualTo(1);
    }

    @Test
    void whenEnvironmentIsProduction_thenOnlyManagersChangeIt() {
        ApiClient editor = signedInAs("EDITOR");
        ApiClient manager = signedInAs("MANAGER");

        assertThat(publishAs(editor, PRODUCTION)).isEqualTo(403);
        assertThat(publishAs(manager, PRODUCTION)).isEqualTo(201);

        JsonNode setting = setting(flowId, PRODUCTION);
        String path = settings(flowId, PRODUCTION) + "/" + setting.path("id").asLong();
        Map<String, Object> off = Map.of(
                "revision",
                0,
                "versionId",
                setting.path("versionId").asLong(),
                "audienceIds",
                List.of(),
                "enforcementMode",
                "MONITOR",
                "enabled",
                false);
        assertThat(editor.put(path, off).status()).isEqualTo(403);
        assertThat(editor.post(path + "/remove", Map.of("revision", 0)).status())
                .isEqualTo(403);
        assertThat(manager.put(path, off).status()).isEqualTo(200);
    }

    @Test
    void whenAccessIsRemoved_thenOpenSessionCannotBeUsed() {
        ApiClient editor = signedInAs("EDITOR");
        String existing = open(editor, Map.of("flowId", flowId));
        String unsaved = open(editor, Map.of("name", "New", "projectId", MAIN));

        admin.put(MAIN_MEMBERS + "/" + idOf(editor), Map.of("accessLevel", "VIEWER"));
        for (String session : List.of(existing, unsaved)) {
            assertThat(editor.get(session).status()).isEqualTo(403);
            assertThat(editor.post(session + "/validate", null).status()).isEqualTo(403);
        }

        admin.delete(MAIN_MEMBERS + "/" + idOf(editor));
        for (String session : List.of(existing, unsaved)) {
            assertThat(editor.get(session).status()).isEqualTo(404);
            assertThat(editor.put(session + "/graph", Map.of("editRevision", 0, "graph", BookingFlow.graph(serviceId)))
                            .status())
                    .isEqualTo(404);
            assertThat(editor.post(session + "/save", Map.of("editRevision", 0)).status())
                    .isEqualTo(404);
            assertThat(editor.post(session + "/finalize", Map.of("editRevision", 0))
                            .status())
                    .isEqualTo(404);
        }
        assertThat(editor.get("/api/v1/editor-sessions").json().path("items").isEmpty())
                .isTrue();
        assertThat(editor.delete(existing).status()).isEqualTo(204);
    }

    @Test
    void whenViewerOpensFlow_thenEditingIsForbidden() {
        ApiClient viewer = signedInAs("VIEWER");

        assertThat(viewer.post("/api/v1/editor-sessions", Map.of("flowId", flowId))
                        .status())
                .isEqualTo(403);
        assertThat(viewer.post("/api/v1/editor-sessions", Map.of("name", "New", "projectId", MAIN))
                        .status())
                .isEqualTo(403);
        assertThat(admin.post("/api/v1/editor-sessions", Map.of("name", "New")).status())
                .isEqualTo(400);
    }

    @Test
    void whenMembersChange_thenTheyAreListedWithTheirLevel() {
        long first = createUser("zoe@guardian.test", "MEMBER");
        long second = createUser("adam@guardian.test", "MEMBER");
        admin.put(MAIN_MEMBERS + "/" + first, Map.of("accessLevel", "VIEWER"));
        admin.put(MAIN_MEMBERS + "/" + second, Map.of("accessLevel", "EDITOR"));
        admin.put(MAIN_MEMBERS + "/" + first, Map.of("accessLevel", "MANAGER"));

        JsonNode items = admin.get(MAIN_MEMBERS).json().path("items");

        assertThat(items.size()).isEqualTo(2);
        assertThat(items.get(0).path("email").asString()).isEqualTo("adam@guardian.test");
        assertThat(items.get(1).path("accessLevel").asString()).isEqualTo("MANAGER");
        assertThat(items.get(1).path("modifiedByName").asString()).isEqualTo("admin@guardian.test");
        assertThat(admin.delete(MAIN_MEMBERS + "/" + first).status()).isEqualTo(204);
        assertThat(admin.delete(MAIN_MEMBERS + "/" + first).status()).isEqualTo(404);
    }

    @Test
    void whenMemberIsRemovedWhileLevelChanges_thenChangeIsRefused() {
        long userId = createUser("asha@guardian.test", "MEMBER");
        addToProject(MAIN, userId, "VIEWER");

        // The request reads the member, and has to wait before it can write.
        ApiClient.Response refused = inOneMoment()
                .send(
                        "lock table project_member in exclusive mode",
                        () -> jdbc.sql("delete from project_member where user_id = ?")
                                .param(userId)
                                .update(),
                        List.of(() -> admin.put(MAIN_MEMBERS + "/" + userId, Map.of("accessLevel", "EDITOR"))))
                .get(0);

        assertThat(refused.status()).as(refused.text()).isEqualTo(409);
        assertThat(refused.code()).isEqualTo("CONFLICT");
        assertThat(refused.json().path("detail").asString()).isEqualTo("The resource was changed concurrently, retry");
        assertThat(count("project_member where user_id = " + userId)).isZero();
        assertThat(count("audit_event where action = 'PROJECT_MEMBER_SET'")).isZero();
    }

    @Test
    void whenLevelInFlowChanges_thenItCountsAtOnce() {
        ApiClient asha = signedInAs("MEMBER");
        grantFlow(idOf(asha), "MANAGER");
        assertThat(publishAs(asha, PRODUCTION)).isEqualTo(201);

        grantFlow(idOf(asha), "VIEWER");

        assertThat(publishAs(asha, PRODUCTION)).isEqualTo(403);
        assertThat(asha.get(flow).json().path("accessLevel").asString()).isEqualTo("VIEWER");
        assertThat(jdbc.sql("select count(*) from audit_event where action = 'FLOW_MEMBER_SET'")
                        .query(Integer.class)
                        .single())
                .isEqualTo(2);
    }

    @Test
    void whenPeopleAreSearched_thenOnlyUsableAccountsAreFound() {
        long asha = createUser("asha@guardian.test", "MEMBER");
        createUser("ashok@guardian.test", "MEMBER");
        createUser("ash-admin@guardian.test", "ADMIN");
        long inactive = createUser("ash-left@guardian.test", "MEMBER");
        admin.patch("/api/v1/users/" + inactive, Map.of("status", "INACTIVE"));
        grantFlow(asha, "VIEWER");

        JsonNode items = admin.get(flow + "/member-candidates?query=ASH").json().path("items");

        assertThat(items.size()).isEqualTo(2);
        assertThat(items.get(0).path("accessLevel").asString()).isEqualTo("VIEWER");
        assertThat(items.get(1).path("accessLevel").isNull()).isTrue();
        assertThat(admin.get(flow + "/member-candidates?query=").status()).isEqualTo(400);
        assertThat(admin.put(MAIN_MEMBERS + "/" + inactive, Map.of("accessLevel", "VIEWER"))
                        .status())
                .isEqualTo(404);
    }

    @Test
    void whenFlowIsHidden_thenItsAudiencesAreNotSuggested() {
        publish(version, STAGING, "team-a");
        String audiences = "/api/v1/environments/" + STAGING + "/audiences";

        assertThat(signedInAs("VIEWER")
                        .get(audiences)
                        .json()
                        .path("audienceIds")
                        .size())
                .isEqualTo(1);
        ApiClient member = signedInAs("MEMBER");
        assertThat(member.get(audiences).json().path("audienceIds").isEmpty()).isTrue();
        grantFlow(idOf(member), "VIEWER");
        assertThat(member.get(audiences).json().path("audienceIds").size()).isEqualTo(1);
    }

    @Test
    void whenListIsPaged_thenHiddenFlowsLeaveNoGaps() {
        long hidden = createProject("Hidden");
        jdbc.sql("insert into flow (project_id, name) select case when n % 2 = 0 then 1 else ? end, 'Flow ' || n "
                        + "from generate_series(1, 6) n")
                .param(hidden)
                .update();
        jdbc.sql("insert into flow_version (flow_id, version) select id, 1 from flow where name like 'Flow %'")
                .update();
        ApiClient viewer = signedInAs("VIEWER");

        JsonNode page = viewer.get(FLOWS + "?limit=4").json();
        JsonNode rest = viewer.get(
                        FLOWS + "?limit=4&cursor=" + page.path("nextCursor").asString())
                .json();

        assertThat(page.path("items").size()).isEqualTo(4);
        assertThat(rest.path("items").size()).isEqualTo(1);
        assertThat(rest.path("nextCursor").isNull()).isTrue();
        assertThat(names(admin.get(FLOWS + "?projectId=" + hidden))).containsExactly("Flow 1", "Flow 3", "Flow 5");
        assertThat(names(viewer.get(FLOWS + "?projectId=" + hidden))).isEmpty();
    }

    private List<String> accessOf(String resource) {
        List<String> people = new ArrayList<>();
        for (JsonNode person : admin.get(resource + "/access").json().path("items")) {
            List<String> grants = new ArrayList<>();
            person.path("grants")
                    .forEach(grant -> grants.add(grant.path("source").asString() + " "
                            + grant.path("accessLevel").asString()));
            people.add(person.path("email").asString() + " "
                    + person.path("accessLevel").asString() + " " + grants);
        }
        return people;
    }

    private void grantFlow(long userId, String level) {
        assertThat(admin.put(flow + "/members/" + userId, Map.of("accessLevel", level))
                        .status())
                .isEqualTo(204);
    }

    private int publishAs(ApiClient client, long environmentId) {
        return client.post(
                        settings(flowId, environmentId),
                        Map.of("versionId", version.json().path("id").asLong()))
                .status();
    }

    private static String open(ApiClient client, Map<String, Object> request) {
        return session(client.post("/api/v1/editor-sessions", request)
                .json()
                .path("id")
                .asString());
    }

    private static long idOf(ApiClient client) {
        return client.get("/api/v1/auth/me").json().path("id").asLong();
    }

    private static List<String> names(ApiClient.Response response) {
        return StreamSupport.stream(response.json().path("items").spliterator(), false)
                .map(item -> item.path("name").asString())
                .toList();
    }
}
