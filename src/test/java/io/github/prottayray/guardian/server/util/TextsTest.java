package io.github.prottayray.guardian.server.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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

    @ParameterizedTest
    @CsvSource({
        "Booking, booking",
        "Hotel  booking (EU) 2, hotel-booking-eu-2",
        "Réservation d'hôtel!, reservation-d-hotel",
        "予約, flow-7",
        "../../etc/passwd, etc-passwd"
    })
    void whenNameBecomesFileName_thenOnlyPlainCharactersAreLeft(String name, String expected) {
        assertThat(Texts.toFileName(name, "flow-7")).isEqualTo(expected);
    }
}
