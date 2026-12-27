package io.github.prottayray.guardian.server.support;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// A copy of a service that does what the SDK does: it loads what it gets, confirms it and reports what it can use.
public final class RunningInstance {

    private static final String NOTHING = "0".repeat(64);

    private final SdkClient sdk;
    private String snapshotId = NOTHING;
    private JsonNode page;
    private @Nullable String storage = "REDIS";

    public RunningInstance(SdkClient sdk) {
        this.sdk = sdk;
        ask();
    }

    public RunningInstance withoutStorage() {
        storage = null;
        return this;
    }

    // The settings of the only flow.
    public JsonNode flow() {
        ask();
        return page.path("flows").get(0);
    }

    public void ask() {
        ApiClient.Response response = sdk.pullKnowing(snapshotId);
        if (response.status() == 200) {
            page = response.json();
        }
    }

    public void confirm() {
        ask();
        snapshotId = page.path("snapshotId").asString();
        ask();
    }

    public void load() {
        confirm();
        report(null);
    }

    public void report(@Nullable String problem) {
        List<Map<String, String>> versions = StreamSupport.stream(
                        page.path("flows").spliterator(), false)
                .flatMap(flow -> StreamSupport.stream(flow.path("versionIds").spliterator(), false))
                .map(id -> problem == null
                        ? Map.of("flowVersionId", id.asString())
                        : Map.of("flowVersionId", id.asString(), "problem", problem))
                .collect(Collectors.toList());
        Map<String, Object> body = storage == null
                ? Map.of("versions", versions)
                : Map.of("versions", versions, "serverSideStorage", storage);
        if (sdk.report(JsonMapper.shared().writeValueAsString(body)).status() != 204) {
            throw new IllegalStateException("The report was refused");
        }
    }
}
