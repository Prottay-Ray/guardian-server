package io.github.prottayray.guardian.server.model;

import java.util.Map;
import java.util.UUID;

// A graph with the keys that an agent used for its stages, so that an answer can name them in the same way.
public record KeyedGraph(FlowGraph graph, Map<UUID, String> agentKeys) {}
