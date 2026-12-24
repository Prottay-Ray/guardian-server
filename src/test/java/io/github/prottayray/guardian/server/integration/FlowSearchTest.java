package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.util.CursorCodec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

class FlowSearchTest extends FlowIntegrationTest {

    private static final String FLOWS = "/api/v1/flows";

    @Test
    void whenNameIsGiven_thenFlowsContainingItAreListed() {
        List.of("Hotel booking", "Refund", "BOOKING change").forEach(this::createDraft);

        assertThat(names("name=booking")).containsExactly("Hotel booking", "BOOKING change");
        assertThat(names("name=%20Booking%20")).containsExactly("Hotel booking", "BOOKING change");
        assertThat(names("name=missing")).isEmpty();
        assertThat(names("name=")).hasSize(3);
    }

    @Test
    void whenNameHasWildcards_thenTheyMatchLiterally() {
        List.of("100% refund", "Late_refund", "Refund").forEach(this::createDraft);

        assertThat(names("name=%25")).containsExactly("100% refund");
        assertThat(names("name=_")).containsExactly("Late_refund");
    }

    @Test
    void whenStateIsGiven_thenOnlyFlowsInThatStateAreListed() {
        createDraft("Draft");
        createFinalized("Finalized");
        createPublished("Published");
        openAndSaveDraft(createPublished("Published with draft"));
        long archived = createPublished("Archived");
        switchOff(archived);
        admin.patch(FLOWS + "/" + archived, Map.of("status", "ARCHIVED"));

        assertThat(names("status=ARCHIVED")).containsExactly("Archived");
        assertThat(names("status=ACTIVE")).doesNotContain("Archived").hasSize(4);
        assertThat(names("published=true")).containsExactly("Published", "Published with draft");
        assertThat(names("published=false")).containsExactly("Draft", "Finalized", "Archived");
        assertThat(names("newestVersionStatus=DRAFT")).containsExactly("Draft", "Published with draft");
        assertThat(names("newestVersionStatus=FINALIZED")).containsExactly("Finalized", "Published", "Archived");
        assertThat(names("published=true&newestVersionStatus=DRAFT&status=ACTIVE&name=with"))
                .containsExactly("Published with draft");
    }

    @Test
    void whenEnvironmentIsGiven_thenOnlyThatOneCountsAsPublished() {
        createPublished("In development");
        publish(createFinalized("In staging"), STAGING);

        assertThat(names("environmentId=" + STAGING)).containsExactly("In staging");
        assertThat(names("published=true&environmentId=" + DEVELOPMENT)).containsExactly("In development");
        assertThat(names("published=false&environmentId=" + STAGING)).containsExactly("In development");
    }

    @Test
    void whenServiceIsGiven_thenNewestAndPublishedVersionsAreSearched() {
        long payment = createService("payment");
        long unused = createService("unused");
        long flowId = createPublished("Moved to payment");
        createPublished("Booking");
        finalizeNextVersion(flowId, BookingFlow.graph(payment));

        assertThat(names("serviceId=" + serviceId)).containsExactly("Moved to payment", "Booking");
        assertThat(names("serviceId=" + payment)).containsExactly("Moved to payment");
        assertThat(names("serviceId=" + unused)).isEmpty();

        finalizeNextVersion(flowId, BookingFlow.graph(unused));

        assertThat(names("serviceId=" + payment)).isEmpty();
    }

    @Test
    void whenSortIsGiven_thenFlowsFollowIt() {
        long first = createPublished("beta");
        createDraft("Gamma");
        createPublished("Alpha");
        openAndSaveDraft(first);

        assertThat(names("")).containsExactly("beta", "Gamma", "Alpha");
        assertThat(names("direction=DESC")).containsExactly("Alpha", "Gamma", "beta");
        assertThat(names("sort=NAME")).containsExactly("Alpha", "beta", "Gamma");
        assertThat(names("sort=NAME&direction=DESC")).containsExactly("Gamma", "beta", "Alpha");
        assertThat(names("sort=PUBLISHED_AT")).containsExactly("beta", "Alpha", "Gamma");
        assertThat(names("sort=PUBLISHED_AT&direction=DESC")).containsExactly("Alpha", "beta", "Gamma");
        assertThat(names("sort=NEWEST_VERSION_MODIFIED_AT&direction=DESC")).containsExactly("beta", "Alpha", "Gamma");

        admin.patch(FLOWS + "/" + first, Map.of("description", "Changed"));

        assertThat(names("sort=MODIFIED_AT&direction=DESC")).first().isEqualTo("beta");
    }

    @ParameterizedTest
    @CsvSource({
        "NAME, ASC",
        "NAME, DESC",
        "CREATED_AT, ASC",
        "CREATED_AT, DESC",
        "MODIFIED_AT, ASC",
        "MODIFIED_AT, DESC",
        "PUBLISHED_AT, ASC",
        "PUBLISHED_AT, DESC",
        "NEWEST_VERSION_MODIFIED_AT, ASC",
        "NEWEST_VERSION_MODIFIED_AT, DESC"
    })
    void whenSortedListIsPaged_thenEveryFlowAppearsOnceInOrder(String sort, String direction) {
        List.of("Refund", "refund", "a:b", "Überweisung").forEach(this::createDraft);
        List.of("REFUND", "Booking").forEach(this::createPublished);
        String query = "status=ACTIVE&sort=" + sort + "&direction=" + direction;

        assertThat(namesByPage(query)).hasSize(6).isEqualTo(names(query));
    }

    @Test
    void whenFlowsWereCreatedAtTheSameTime_thenPagingStillReturnsEachOnce() {
        List.of("One", "Two", "Three").forEach(this::createDraft);
        jdbc.sql("update flow set created_at = now()").update();

        assertThat(namesByPage("sort=CREATED_AT")).containsExactly("One", "Two", "Three");
        assertThat(namesByPage("sort=CREATED_AT&direction=DESC")).containsExactly("Three", "Two", "One");
    }

    @Test
    void whenCursorBelongsToAnotherOrder_thenItIsRejected() {
        List.of("One", "Two").forEach(this::createDraft);
        String cursor = admin.get(FLOWS + "?limit=1&sort=NAME")
                .json()
                .path("nextCursor")
                .asString();

        assertThat(admin.get(FLOWS + "?sort=NAME&cursor=" + cursor).status()).isEqualTo(200);
        assertInvalidCursor("sort=NAME&direction=DESC", cursor);
        assertInvalidCursor("sort=CREATED_AT", cursor);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "CREATED_AT:ASC:x:", "CREATED_AT:ASC:1:yesterday"})
    void whenCursorIsMalformed_thenItIsRejected(String content) {
        assertInvalidCursor("", CursorCodec.encode(content));
    }

    @ParameterizedTest
    @CsvSource({"sort, SIZE", "direction, UP", "status, DELETED", "published, maybe", "serviceId, booking"})
    void whenParameterIsInvalid_thenErrorNamesItWithoutInternals(String parameter, String value) {
        ApiClient.Response response = admin.get(FLOWS + "?" + parameter + "=" + value);

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.code()).isEqualTo("INVALID_REQUEST");
        JsonNode error = response.json().path("errors").get(0);
        assertThat(error.path("field").asString()).isEqualTo(parameter);
        assertThat(error.path("message").asString()).isEqualTo("is not a valid value");
    }

    private void assertInvalidCursor(String query, String cursor) {
        ApiClient.Response response = admin.get(FLOWS + "?" + query + "&cursor=" + cursor);
        assertThat(response.status()).isEqualTo(400);
        assertThat(response.code()).isEqualTo("INVALID_CURSOR");
    }

    private void createDraft(String name) {
        save(openNewFlow(name), 0);
    }

    private ApiClient.Response createFinalized(String name) {
        return finalizeNewFlow(name, BookingFlow.graph(serviceId));
    }

    private long createPublished(String name) {
        return publish(createFinalized(name)).json().path("id").asLong();
    }

    private void openAndSaveDraft(long flowId) {
        save(openFlow(flowId), 0);
    }

    private List<String> names(String query) {
        return namesOf(admin.get(FLOWS + "?" + query));
    }

    private List<String> namesByPage(String query) {
        List<String> names = new ArrayList<>();
        String cursor = "";
        do {
            ApiClient.Response page = admin.get(
                    FLOWS + "?limit=1&" + query + "&cursor=" + URLEncoder.encode(cursor, StandardCharsets.UTF_8));
            names.addAll(namesOf(page));
            cursor = page.json().path("nextCursor").asString("");
        } while (!cursor.isEmpty());
        return names;
    }

    private static List<String> namesOf(ApiClient.Response response) {
        assertThat(response.status()).as(response.json().toString()).isEqualTo(200);
        return StreamSupport.stream(response.json().path("items").spliterator(), false)
                .map(flow -> flow.path("name").asString())
                .toList();
    }
}
