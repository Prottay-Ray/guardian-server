package io.github.prottayray.guardian.server.util;

import lombok.experimental.UtilityClass;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.EnumFeature;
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

    // For a file that anybody could have written. A value has to have the type of its field, so "5" is no number.
    public JsonMapper forFiles(int deepest) {
        StreamReadConstraints constraints =
                StreamReadConstraints.builder().maxNestingDepth(deepest).build();
        return JsonMapper.builder(
                        JsonFactory.builder().streamReadConstraints(constraints).build())
                .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                .build();
    }
}
