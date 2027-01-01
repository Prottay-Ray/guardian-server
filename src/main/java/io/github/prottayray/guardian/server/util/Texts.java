package io.github.prottayray.guardian.server.util;

import java.text.Normalizer;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public final class Texts {

    private static final Pattern EMAIL = Pattern.compile("[^\\s<>\"]+@[^\\s<>\"]+");

    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final Pattern OTHER_CHARACTERS = Pattern.compile("[^a-z0-9]+");

    private static final Pattern INVISIBLE = Pattern.compile("[\\p{C}\\p{Z}\\u115F\\u1160\\u3164\\uFFA0]+");

    // Dots exist in several scripts, and all of them work in an address.
    private static final Pattern LINK =
            Pattern.compile("\\S[.\\u3002\\uFF0E\\uFF61:/@\\\\]\\S|://|[0-9][0-9 ()/+-]{3,}[0-9]");

    private Texts() {}

    public static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value;
    }

    public static String withoutEmails(@Nullable String value) {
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

    // For a name that a stranger chose. Without characters that nobody sees, or that turn the text around them.
    public static @Nullable String toVisibleLine(@Nullable String value, int longest) {
        if (value == null) {
            return null;
        }
        String line = INVISIBLE.matcher(value).replaceAll(" ").strip();
        if (line.length() <= longest) {
            return blankToNull(line);
        }
        int end = Character.isLowSurrogate(line.charAt(longest)) ? longest - 1 : longest;
        return line.substring(0, end).strip();
    }

    /*
     * A name for an email. Programs for email turn addresses and numbers into links, so a name with one would let a
     * stranger put a link into a message of Guardian. Then it is left out.
     */
    public static @Nullable String toGreeting(String name) {
        String line = toVisibleLine(name, name.length());
        return line == null || LINK.matcher(line).find() ? null : line;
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
