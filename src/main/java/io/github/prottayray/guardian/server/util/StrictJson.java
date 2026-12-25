package io.github.prottayray.guardian.server.util;

import lombok.experimental.UtilityClass;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/*
 * For what callers send. A misspelled field must not be ignored: without its audiences, a flow is published for the
 * whole environment. What the server itself stored is read without this, because a newer version may have written it.
 */
@UtilityClass
public class StrictJson {

    public JsonMapper from(JsonMapper mapper) {
        return mapper.rebuild()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
    }
}
