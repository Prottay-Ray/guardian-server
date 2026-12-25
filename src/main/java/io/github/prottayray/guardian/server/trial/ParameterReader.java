package io.github.prottayray.guardian.server.trial;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.tomcat.util.http.fileupload.MultipartStream;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

// Reads the parameters of a request as @RequestParam does: those of the address, and the fields of a form.
final class ParameterReader {

    private static final Set<String> METHODS_WITH_FORM = Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final int BUFFER_SIZE = 4096;

    private final Map<String, List<String>> values = new LinkedHashMap<>();

    private ParameterReader() {}

    static Map<String, String> read(String method, String query, @Nullable MediaType type, String body) {
        ParameterReader reader = new ParameterReader();
        // Tomcat has the parts of a multipart body before the query, and the fields of a form after it.
        if (isMultipart(type)) {
            reader.addParts(type.getParameter("boundary"), body);
        }
        reader.addEncoded(query);
        if (isForm(type) && METHODS_WITH_FORM.contains(method)) {
            reader.addEncoded(body);
        }
        Map<String, String> joined = new LinkedHashMap<>();
        reader.values.forEach((name, all) -> joined.put(name, String.join(",", all)));
        return joined;
    }

    static boolean isForm(@Nullable MediaType type) {
        return MediaType.APPLICATION_FORM_URLENCODED.equalsTypeAndSubtype(type);
    }

    private static boolean isMultipart(@Nullable MediaType type) {
        return type != null && "multipart".equalsIgnoreCase(type.getType());
    }

    private void addEncoded(String parameters) {
        for (String parameter : parameters.split("&")) {
            String[] sides = parameter.split("=", 2);
            if (!sides[0].isEmpty()) {
                add(decode(sides[0]), sides.length == 1 ? "" : decode(sides[1]));
            }
        }
    }

    private void addParts(@Nullable String boundary, String body) {
        if (boundary == null) {
            return;
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        try {
            MultipartStream parts = new MultipartStream(
                    new ByteArrayInputStream(bytes), boundary.getBytes(StandardCharsets.UTF_8), BUFFER_SIZE, null);
            for (boolean hasNext = parts.skipPreamble(); hasNext; hasNext = parts.readBoundary()) {
                addPart(parts);
            }
        } catch (IOException | IllegalArgumentException exception) {
            // The application cannot read them either.
            values.clear();
        }
    }

    private void addPart(MultipartStream parts) throws IOException {
        String headers = parts.readHeaders();
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        parts.readBodyData(content);
        headers.lines()
                .filter(line -> line.regionMatches(
                        true, 0, HttpHeaders.CONTENT_DISPOSITION, 0, HttpHeaders.CONTENT_DISPOSITION.length()))
                .map(line -> ContentDisposition.parse(
                        line.substring(line.indexOf(':') + 1).strip()))
                .filter(field -> field.getName() != null && field.getFilename() == null)
                .forEach(field -> add(field.getName(), content.toString(StandardCharsets.UTF_8)));
    }

    private void add(String name, String value) {
        values.computeIfAbsent(name, missing -> new ArrayList<>()).add(value);
    }

    private static String decode(String text) {
        return URLDecoder.decode(text, StandardCharsets.UTF_8);
    }
}
