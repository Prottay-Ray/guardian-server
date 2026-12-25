package io.github.prottayray.guardian.server.util;

import java.time.Duration;
import java.util.Locale;
import java.util.regex.Pattern;

public final class Texts {

    private static final Pattern EMAIL = Pattern.compile("[^\\s<>\"]+@[^\\s<>\"]+");

    private Texts() {}

    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    public static String withoutEmails(String value) {
        return value == null ? "" : EMAIL.matcher(value).replaceAll("<email>");
    }

    // For names that people have to tell apart.
    public static String toComparable(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    // Names the largest unit that divides the duration without a remainder.
    public static String describe(Duration duration) {
        if (duration.toMinutesPart() != 0) {
            return count(duration.toMinutes(), "minute");
        }
        return count(duration.toHours(), "hour");
    }

    private static String count(long number, String unit) {
        return number + " " + unit + (number == 1 ? "" : "s");
    }
}
