package io.github.prottayray.guardian.server.util;

import java.text.Normalizer;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Pattern;

public final class Texts {

    private static final Pattern EMAIL = Pattern.compile("[^\\s<>\"]+@[^\\s<>\"]+");

    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final Pattern OTHER_CHARACTERS = Pattern.compile("[^a-z0-9]+");

    private Texts() {}

    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    public static String withoutEmails(String value) {
        return value == null ? "" : EMAIL.matcher(value).replaceAll("<email>");
    }

    // Lower case letters and digits with - in between, such as booking-2 for "Booking 2".
    public static String toFileName(String value, String fallback) {
        String letters = ACCENTS.matcher(Normalizer.normalize(value, Normalizer.Form.NFD))
                .replaceAll("");
        String name = OTHER_CHARACTERS.matcher(letters.toLowerCase(Locale.ROOT)).replaceAll("-");
        String trimmed = name.replaceAll("^-|-$", "");
        return trimmed.isEmpty() ? fallback : trimmed;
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
