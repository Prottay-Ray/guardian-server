package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.enums.StoragePolicy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/*
 * The runs that the steps started. One of them can be in the cookie of the browser. The others are in Redis: those of
 * other users, and those that the browser replaced with a new one.
 */
final class KnownRuns {

    private final Map<Integer, RunState> runs = new TreeMap<>();
    private @Nullable Integer browserRun;
    private int lastId;

    // Also one that has expired or ended, because the browser still sends its cookie.
    Optional<RunState> ofBrowser() {
        return Optional.ofNullable(browserRun).map(runs::get);
    }

    boolean isOfBrowser(RunState run) {
        return Integer.valueOf(run.id()).equals(browserRun);
    }

    List<RunState> all() {
        return List.copyOf(runs.values());
    }

    void start(RunState run) {
        browserRun = add(run);
    }

    // The next state is null when the run ends. Only a browser that sent its own run gets a new cookie.
    void moveOn(Decision decision, @Nullable RunState next, boolean isBrowser) {
        RunState before = decision.before();
        Integer id = null;
        if (next != null) {
            id = add(next);
        } else if (before != null) {
            runs.put(before.id(), before.ended());
        }
        if (isBrowser && !decision.isLookedUp()) {
            browserRun = id;
        }
        // Nobody can send the cookie of any other run.
        runs.values().removeIf(run -> run.storage() == StoragePolicy.CLIENT && !isOfBrowser(run));
    }

    private int add(RunState run) {
        int id = run.id();
        if (id == RunState.NEW) {
            lastId++;
            id = lastId;
        }
        runs.put(id, run.withId(id));
        return id;
    }
}
