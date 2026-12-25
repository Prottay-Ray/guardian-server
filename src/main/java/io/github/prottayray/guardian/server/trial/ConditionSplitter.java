package io.github.prottayray.guardian.server.trial;

import java.util.ArrayList;
import java.util.List;

// Splits an expression where && joins its conditions, and leaves everything inside of brackets and texts alone.
final class ConditionSplitter {

    private static final int TRIPLE = 3;
    // Each one is compiled on its own, which takes time.
    private static final int MAX_SECTIONS = 30;

    private final String source;
    private final List<Section> sections = new ArrayList<>();
    private int start;
    private int depth;
    private boolean isJoinedOtherwise;

    private ConditionSplitter(String source) {
        this.source = source;
    }

    static List<Section> split(String source) {
        ConditionSplitter splitter = new ConditionSplitter(source);
        splitter.scan();
        // || and ?: bind less than &&, so then the conditions do not belong to the whole expression.
        boolean isWhole = splitter.isJoinedOtherwise || splitter.sections.size() > MAX_SECTIONS;
        return isWhole ? List.of(whole(source)) : splitter.sections;
    }

    static Section whole(String source) {
        return new ConditionSplitter(source).trimmed(0, source.length());
    }

    private void scan() {
        int position = 0;
        while (position < source.length()) {
            position = read(position);
        }
        sections.add(trimmed(start, source.length()));
    }

    // Returns where to go on.
    private int read(int position) {
        char character = source.charAt(position);
        if (character == '"' || character == '\'') {
            return endOfText(position, character);
        }
        if (source.startsWith("//", position)) {
            return endOfLine(position);
        }
        if (source.startsWith("&&", position)) {
            return endOfAnd(position);
        }
        depth += depthChangeOf(character);
        isJoinedOtherwise |= depth == 0 && (character == '|' || character == '?');
        return position + 1;
    }

    private static int depthChangeOf(char character) {
        return switch (character) {
            case '(', '[', '{' -> 1;
            case ')', ']', '}' -> -1;
            default -> 0;
        };
    }

    private int endOfAnd(int position) {
        int end = position + "&&".length();
        if (depth == 0) {
            sections.add(trimmed(start, position));
            start = end;
        }
        return end;
    }

    private int endOfLine(int position) {
        int end = source.indexOf('\n', position);
        return end < 0 ? source.length() : end;
    }

    private int endOfText(int position, char quote) {
        String triple = String.valueOf(quote).repeat(TRIPLE);
        String end = source.startsWith(triple, position) ? triple : String.valueOf(quote);
        boolean isRaw = position > 0 && Character.toLowerCase(source.charAt(position - 1)) == 'r';
        int current = position + end.length();
        while (current < source.length() && !source.startsWith(end, current)) {
            current += !isRaw && source.charAt(current) == '\\' ? 2 : 1;
        }
        return Math.min(current + end.length(), source.length());
    }

    private Section trimmed(int from, int to) {
        int first = from;
        int last = to;
        while (first < last && Character.isWhitespace(source.charAt(first))) {
            first++;
        }
        while (first < last && Character.isWhitespace(source.charAt(last - 1))) {
            last--;
        }
        return new Section(first, last);
    }
}
