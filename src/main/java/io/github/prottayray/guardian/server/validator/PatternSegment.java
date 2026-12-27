package io.github.prottayray.guardian.server.validator;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
 * What a regular expression has after one of its slashes, and how it writes the slash. The first one has no slash.
 * A slash in a group or in a character class does not count, because the text around it can be one of several.
 */
record PatternSegment(String slash, String text) {

    private static final Pattern TOKEN = Pattern.compile("\\\\.|\\[:\\^?\\w+:]|\\[\\^?]?|[^\\\\\\[]", Pattern.DOTALL);
    private static final Pattern SLASH = Pattern.compile("\\\\?/");
    private static final String NAMED_CLASS = "[:";

    static List<PatternSegment> split(String pattern) {
        List<PatternSegment> segments = new ArrayList<>();
        Matcher tokens = TOKEN.matcher(pattern);
        String slash = "";
        int start = 0;
        int depth = 0;
        boolean isInClass = false;
        while (tokens.find()) {
            String token = tokens.group();
            if (isInClass) {
                isInClass = !endsClass(token);
            } else if (startsClass(token)) {
                isInClass = true;
            } else if (depth == 0 && SLASH.matcher(token).matches()) {
                segments.add(new PatternSegment(slash, pattern.substring(start, tokens.start())));
                slash = token;
                start = tokens.end();
            } else {
                depth += changeOfDepth(token);
            }
        }
        segments.add(new PatternSegment(slash, pattern.substring(start)));
        return segments;
    }

    private static boolean startsClass(String token) {
        return token.startsWith("[") && !token.startsWith(NAMED_CLASS);
    }

    private static boolean endsClass(String token) {
        return token.endsWith("]") && !token.startsWith("\\") && !token.startsWith(NAMED_CLASS);
    }

    private static int changeOfDepth(String token) {
        return switch (token) {
            case "(" -> 1;
            case ")" -> -1;
            default -> 0;
        };
    }
}
