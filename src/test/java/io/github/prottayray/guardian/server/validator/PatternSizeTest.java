package io.github.prottayray.guardian.server.validator;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.re2j.Pattern;
import com.google.re2j.PatternSyntaxException;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PatternSizeTest {

    private static final int PATTERNS = 200_000;
    // Beginning, end and the step that takes any prefix.
    private static final int FIXED_STEPS = 5;
    private static final List<String> PARTS = List.of(
            "x",
            "é",
            "(",
            ")",
            "(?:",
            "(?i)",
            "(?P<n>",
            "[",
            "]",
            "[^]a]",
            "[a-z]",
            "[[:alpha:]]",
            "|",
            "*",
            "+?",
            "?",
            "{7}",
            "{2,}",
            "{3,9}",
            "{0,8}",
            "{,4}",
            "{",
            "}",
            "\\Q",
            "\\E",
            "\\Qab\\E",
            "\\Q\\E",
            "\\\\",
            "\\x{41}",
            "\\p{Greek}",
            "\\pL",
            "\\{",
            "\\[",
            "\\(",
            "\\d",
            "^",
            "$",
            "\\b",
            ".");

    @ParameterizedTest
    @ValueSource(
            strings = {
                "((x{1000}){1000}){1000}",
                "(x{1000}(?i){1000}){1000}",
                "((\\Q)\\Ex{1000}){1000}){1000}",
                "((\\Q[\\Ex{1000}){1000}){1000}",
                "((x{1,1000}){1,1000}){1000,}"
            })
    void whenRepetitionsAreInsideOfEachOther_thenTheyMultiply(String pattern) {
        assertThat(PatternSize.estimate(pattern)).isGreaterThan(100_000_000);
    }

    @Test
    void whenPatternIsOrdinary_thenEstimateIsSmall() {
        assertThat(PatternSize.estimate("^/bookings/[0-9a-f]{8}(-[0-9a-f]{4}){3}/(pay|cancel)$"))
                .isBetween(30L, 80L);
        assertThat(PatternSize.estimate("\\x{10FFFF}\\p{Greek}[x{1000}]\\Qx{1000}\\E"))
                .isLessThan(20);
    }

    // The seed is fixed, so a failure can be repeated.
    @Test
    void whenPatternIsAnything_thenEstimateIsNotTooLow() {
        Random random = new Random(1);
        int compiled = 0;
        for (int count = 0; count < PATTERNS; count++) {
            StringBuilder pattern = new StringBuilder();
            random.ints(random.nextInt(1, 12), 0, PARTS.size()).forEach(part -> pattern.append(PARTS.get(part)));
            int size = sizeOf(pattern.toString());
            compiled += size > 0 ? 1 : 0;
            assertThat(2 * PatternSize.estimate(pattern.toString()) + FIXED_STEPS)
                    .as(pattern.toString())
                    .isGreaterThanOrEqualTo(size);
        }
        assertThat(compiled).isGreaterThan(PATTERNS / 20);
    }

    private static int sizeOf(String pattern) {
        try {
            return Pattern.compile(pattern).programSize();
        } catch (PatternSyntaxException exception) {
            return 0;
        }
    }
}
