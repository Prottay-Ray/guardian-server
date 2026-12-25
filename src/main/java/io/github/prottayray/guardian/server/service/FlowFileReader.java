package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ProblemDetails;
import io.github.prottayray.guardian.server.mapper.FlowFileMapper;
import io.github.prottayray.guardian.server.model.FlowFile;
import io.github.prottayray.guardian.server.util.StrictJson;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.InputCoercionException;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.core.exc.StreamReadException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.json.JsonMapper;

/*
 * Reads a flow file that anybody could have written. It accepts what the SDK accepts, and an answer names the place of
 * every mistake. Whether the flow makes sense is checked in the editor, as for every other flow.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FlowFileReader {

    private static final String FILE = "file";
    private static final String FORMAT_VERSION = "formatVersion";
    // A stage with its validator is 4 deep.
    private static final int DEEPEST = 10;

    private static final JsonMapper MAPPER = StrictJson.forFiles(DEEPEST);

    private final Validator validator;

    public FlowFile read(String text) {
        try {
            JsonNode content = MAPPER.readTree(text);
            requireKnownFormat(content);
            FlowFile file = MAPPER.treeToValue(content, FlowFile.class);
            requireComplete(file);
            log.debug("Read a flow file with {} stages", file.stages().size());
            return file;
        } catch (JacksonException exception) {
            throw invalid(List.of(explain(exception)));
        }
    }

    // Comes first, because another version can have fields that would only look like mistakes.
    private static void requireKnownFormat(JsonNode content) {
        if (!content.isObject()) {
            throw invalid(List.of(problem(FILE, "is not an object with the fields of a flow")));
        }
        JsonNode version = content.path(FORMAT_VERSION);
        if (!version.isInt() || version.intValue() != FlowFile.FORMAT_VERSION) {
            throw invalid(List.of(problem(
                    at(FORMAT_VERSION),
                    "must be " + FlowFile.FORMAT_VERSION + ", the only format that this version of Guardian reads")));
        }
    }

    private void requireComplete(FlowFile file) {
        List<Map<String, String>> problems = validator.validate(file).stream()
                .map(violation -> problem(at(violation.getPropertyPath().toString()), violation.getMessage()))
                .sorted(Comparator.comparing(problem -> problem.get("field")))
                .collect(Collectors.toCollection(ArrayList::new));
        if (problems.isEmpty()) {
            problems.addAll(findWrongKeys(file));
        }
        if (!problems.isEmpty()) {
            throw invalid(problems);
        }
    }

    private static List<Map<String, String>> findWrongKeys(FlowFile file) {
        List<Map<String, String>> problems = new ArrayList<>();
        Set<UUID> keys = new HashSet<>();
        for (int index = 0; index < file.stages().size(); index++) {
            if (!keys.add(FlowFileMapper.toKey(file.stages().get(index).stageKey()))) {
                problems.add(problem(at("stages[" + index + "].stageKey"), "is the key of another stage too"));
            }
        }
        for (int index = 0; index < file.connectors().size(); index++) {
            FlowFile.FileConnector connector = file.connectors().get(index);
            Map<String, String> ends =
                    Map.of("fromStageKey", connector.fromStageKey(), "toStageKey", connector.toStageKey());
            for (Map.Entry<String, String> end : ends.entrySet()) {
                if (!keys.contains(FlowFileMapper.toKey(end.getValue()))) {
                    problems.add(problem(at("connectors[" + index + "]." + end.getKey()), "is not the key of a stage"));
                }
            }
        }
        return problems;
    }

    // The messages of the library name Java classes and repeat parts of the file.
    private static Map<String, String> explain(JacksonException exception) {
        if (exception instanceof UnrecognizedPropertyException) {
            return problem(at(ProblemDetails.pathOf(exception)), "is not a known field");
        }
        if (exception instanceof StreamConstraintsException) {
            return problem(FILE, "has values inside of each other that are too deep, or a number that is too long");
        }
        if (exception instanceof StreamReadException && !(exception instanceof InputCoercionException)) {
            return problem(
                    FILE,
                    "is not valid JSON, or has the same field twice. See line "
                            + exception.getLocation().getLineNr() + ", column "
                            + exception.getLocation().getColumnNr());
        }
        return problem(at(ProblemDetails.pathOf(exception)), "is not a valid value");
    }

    private static String at(String path) {
        return path.isEmpty() ? FILE : FILE + "." + path;
    }

    private static Map<String, String> problem(String field, String message) {
        return Map.of("field", field, "message", message);
    }

    private static ApiException invalid(List<Map<String, String>> problems) {
        return new ApiException(ErrorCode.INVALID_REQUEST, "This is not a valid flow file", Map.of("errors", problems));
    }
}
