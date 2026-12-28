package io.github.prottayray.guardian.server.model;

import java.util.Map;

// By ID. A flow that the reader may not see is missing.
public record AgentTokenNames(ActorNames actors, Map<Long, String> projects, Map<Long, FlowName> flows) {}
