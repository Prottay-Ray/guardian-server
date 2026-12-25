package io.github.prottayray.guardian.server.validator;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
 * Estimates how many steps a regular expression has once it is compiled, without compiling it. Repetitions are written
 * out then, and those inside of each other multiply: ((x{1000}){1000}){1000} would fill the memory of the server.
 * Where the syntax is unusual, the estimate is rather too high than too low.
 */
final class PatternSize {

    private static final long HIGHEST = Integer.MAX_VALUE;
    private static final Pattern REPETITION = Pattern.compile("\\{(?<least>[0-9]{1,9})(,(?<most>[0-9]{0,9}))?}");
    // Changes how the rest is read, and is no part that can be repeated.
    private static final Pattern FLAGS = Pattern.compile("\\(\\?[A-Za-z-]*\\)");
    // As in \x{10FFFF} or \p{Greek}. The braces belong to the character.
    private static final Pattern NAMED_CHARACTER = Pattern.compile("\\\\[xpP]\\{[^}]*}");

    private final String pattern;
    // The sizes of what comes before each open bracket.
    private final Deque<Long> outside = new ArrayDeque<>();
    private long before;
    // The part that a repetition would apply to.
    private long last;

    private PatternSize(String pattern) {
        this.pattern = pattern;
    }

    static long estimate(String pattern) {
        PatternSize size = new PatternSize(pattern);
        int position = 0;
        while (position < pattern.length()) {
            position = size.read(position);
        }
        while (!size.outside.isEmpty()) {
            size.closeGroup();
        }
        return size.before + size.last;
    }

    // Returns where to go on.
    private int read(int position) {
        return switch (pattern.charAt(position)) {
            case '\\' -> readEscape(position);
            case '[' -> readClass(position);
            case '(' -> openGroup(position);
            case ')' -> {
                closeGroup();
                yield position + 1;
            }
            case '{' -> readRepetition(position);
            default -> add(1, position + 1);
        };
    }

    private int add(long size, int end) {
        before = Math.min(before + last, HIGHEST);
        last = size;
        return end;
    }

    private int readEscape(int position) {
        if (pattern.startsWith("\\Q", position)) {
            return readQuotation(position + 2);
        }
        Matcher named = at(NAMED_CHARACTER, position);
        return add(1, named.lookingAt() ? named.end() : position + 2);
    }

    private int readQuotation(int start) {
        int found = pattern.indexOf("\\E", start);
        int end = found < 0 ? pattern.length() : found;
        for (int index = start; index < end; index++) {
            add(1, index);
        }
        return found < 0 ? end : end + 2;
    }

    // A bracket right at the beginning is a character of the class.
    private int readClass(int position) {
        int current = pattern.startsWith("[^", position) ? position + 2 : position + 1;
        int first = current;
        while (current < pattern.length() && (pattern.charAt(current) != ']' || current == first)) {
            current += pattern.charAt(current) == '\\' ? 2 : 1;
        }
        return add(1, current + 1);
    }

    private int openGroup(int position) {
        Matcher flags = at(FLAGS, position);
        if (flags.lookingAt()) {
            return flags.end();
        }
        outside.push(Math.min(before + last, HIGHEST));
        before = 0;
        last = 0;
        return position + 1;
    }

    private void closeGroup() {
        // The brackets also remember where the group was found.
        last = Math.min(before + last + 2, HIGHEST);
        before = outside.isEmpty() ? 0 : outside.pop();
    }

    private int readRepetition(int position) {
        Matcher repetition = at(REPETITION, position);
        if (!repetition.lookingAt()) {
            return add(1, position + 1);
        }
        long times = Long.parseLong(repetition.group("least")) + 1;
        String most = repetition.group("most");
        if (most != null && !most.isEmpty()) {
            // Each time that can be left out needs another step.
            times = Math.max(times, 2 * Long.parseLong(most));
        }
        last = Math.min(last * times, HIGHEST);
        return repetition.end();
    }

    private Matcher at(Pattern part, int position) {
        return part.matcher(pattern).region(position, pattern.length());
    }
}
