package io.github.prottayray.guardian.server.mcp;

import io.github.prottayray.guardian.server.model.Caller;
import java.util.function.BiFunction;

// A tool that checks the expressions of flows only runs when the server has time for it.
public record AgentTool<T>(
        String name,
        ToolDefinition definition,
        Class<T> argumentsType,
        BiFunction<T, Caller, Object> action,
        boolean checksExpressions) {

    AgentTool(String name, ToolDefinition definition, Class<T> argumentsType, BiFunction<T, Caller, Object> action) {
        this(name, definition, argumentsType, action, false);
    }
}
