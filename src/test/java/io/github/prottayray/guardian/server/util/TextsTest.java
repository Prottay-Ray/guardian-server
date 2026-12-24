package io.github.prottayray.guardian.server.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class TextsTest {

    @Test
    void whenDurationIsDescribed_thenLargestExactUnitIsUsed() {
        assertThat(Texts.describe(Duration.ofMinutes(1))).isEqualTo("1 minute");
        assertThat(Texts.describe(Duration.ofMinutes(90))).isEqualTo("90 minutes");
        assertThat(Texts.describe(Duration.ofHours(1))).isEqualTo("1 hour");
        assertThat(Texts.describe(Duration.ofHours(24))).isEqualTo("24 hours");
    }

    @Test
    void whenTextNamesEmails_thenTheyAreRemoved() {
        assertThat(Texts.withoutEmails("550 <asha@guardian.test>: unknown, not ravi@guardian.test"))
                .isEqualTo("550 <<email>>: unknown, not <email>");
        assertThat(Texts.withoutEmails(null)).isEmpty();
    }
}
