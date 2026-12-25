package io.github.prottayray.guardian.server.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.StreamSupport;
import tools.jackson.databind.JsonNode;

// Compares every error that the tests receive with the OpenAPI document.
final class ErrorDocumentation {

    private record ReceivedError(String method, String path, ApiClient.Response response) {}

    private static final int FIRST_ERROR = 400;
    // Any endpoint can answer with these, whatever it does.
    private static final Set<Integer> PROTOCOL_ERRORS = Set.of(405, 406, 415);
    private static final Queue<ReceivedError> RECEIVED = new ConcurrentLinkedQueue<>();

    private static JsonNode document;

    private ErrorDocumentation() {}

    static boolean isLoaded() {
        return document != null;
    }

    static void load(JsonNode openApi) {
        document = openApi;
        RECEIVED.clear();
    }

    static void record(String method, String path, ApiClient.Response response) {
        if (response.status() >= FIRST_ERROR && !PROTOCOL_ERRORS.contains(response.status())) {
            RECEIVED.add(new ReceivedError(method, path.replaceFirst("\\?.*", ""), response));
        }
    }

    static void verify() {
        for (ReceivedError error = RECEIVED.poll(); error != null; error = RECEIVED.poll()) {
            verify(error);
        }
    }

    private static void verify(ReceivedError error) {
        JsonNode operation = operationOf(error);
        if (operation.isMissingNode()) {
            return;
        }
        String name = error.method() + " " + error.path() + " "
                + error.response().status() + " " + error.response().code();
        JsonNode documented =
                operation.path("responses").path(String.valueOf(error.response().status()));
        assertThat(documented.path("description").asString(""))
                .as(name + " is in the description")
                .contains("`" + error.response().code() + "`");
        verifySchema(error.response(), documented, name);
    }

    private static void verifySchema(ApiClient.Response response, JsonNode documented, String name) {
        JsonNode schema =
                documented.path("content").path("application/problem+json").path("schema");
        List<JsonNode> matching = StreamSupport.stream(
                        (schema.has("oneOf") ? schema.path("oneOf") : List.of(schema)).spliterator(), false)
                .map(ErrorDocumentation::resolve)
                .filter(problem -> texts(problem.path("properties").path("code").path("enum"))
                        .contains(response.code()))
                .toList();
        assertThat(matching).as(name + " is documented").hasSize(1);
        assertThat(response.json().propertyNames())
                .as(name + " has the documented fields")
                .isSubsetOf(matching.get(0).path("properties").propertyNames())
                .containsAll(texts(matching.get(0).path("required")));
    }

    private static JsonNode operationOf(ReceivedError error) {
        return document.path("paths").properties().stream()
                .filter(path -> error.path().matches(path.getKey().replaceAll("\\{[^}]+}", "[^/]+")))
                .min(Map.Entry.comparingByKey(
                        (first, second) -> Boolean.compare(first.contains("{"), second.contains("{"))))
                .map(path -> path.getValue().path(error.method().toLowerCase()))
                .orElse(document.path("none"));
    }

    private static JsonNode resolve(JsonNode schema) {
        String reference = schema.path("$ref").asString("");
        return document.path("components").path("schemas").path(reference.substring(reference.lastIndexOf('/') + 1));
    }

    private static List<String> texts(JsonNode values) {
        return StreamSupport.stream(values.spliterator(), false)
                .map(JsonNode::asString)
                .toList();
    }
}
