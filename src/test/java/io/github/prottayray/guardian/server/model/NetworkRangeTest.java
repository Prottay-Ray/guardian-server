package io.github.prottayray.guardian.server.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class NetworkRangeTest {

    @ParameterizedTest
    @CsvSource({
        "10.0.0.0/8, 10.255.255.255, true",
        "10.0.0.0/8, 11.0.0.0, false",
        "0.0.0.0/0, 203.0.113.9, true",
        "0.0.0.0/0, 2001:db8::1, false",
        "192.0.2.128/25, 192.0.2.127, false",
        "192.0.2.128/25, 192.0.2.128, true",
        "192.0.2.7, 192.0.2.7, true",
        "192.0.2.7, 192.0.2.8, false",
        "2001:db8::/32, 2001:db8:ffff::1, true",
        "2001:db8::/32, 2001:db9::1, false",
        "::/0, 2001:db8::1, true",
        "::1, 0:0:0:0:0:0:0:1, true",
        "10.0.0.0/8, ::ffff:10.1.2.3, true",
        "::ffff:10.0.0.0/104, 10.1.2.3, true",
        "::ffff:10.1.2.3, 10.1.2.3, true",
        "ff00::/8, ff02::1, true"
    })
    void whenAddressIsCompared_thenOnlyTheRangeMatches(String range, String address, boolean contained) {
        assertThat(NetworkRange.of(range)
                        .contains(NetworkRange.parseAddress(address).orElseThrow()))
                .isEqualTo(contained);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "example.com",
                "10.0.0",
                "10.0.0.256",
                "010.0.0.1",
                "10.0.0.0/33",
                "10.0.0.0/",
                "10.0.0.0/-1",
                "10.0.0.0/8/8",
                "2001:db8::/129",
                "2001::db8::1",
                "::ffff:10.0.0.0/95",
                "fe80::1%eth0",
                "10.0.0.1:80",
                " 10.0.0.1"
            })
    void whenTextIsNoRange_thenItIsRejected(String text) {
        assertThatThrownBy(() -> NetworkRange.of(text)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void whenTextHasVeryManyColons_thenItIsRejectedAtOnce() {
        String text = ":".repeat(200_000) + "x";

        assertThat(assertTimeoutPreemptively(Duration.ofSeconds(2), () -> NetworkRange.parseAddress(text)))
                .isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "2001:DB8:0:0::/32, 2001:db8::/32",
        "::/0, ::/0",
        "::1, ::1/128",
        "2001:db8:0:0:1:0:0:0, 2001:db8:0:0:1::/128",
        "1:0:2:3:4:5:6:7, 1:0:2:3:4:5:6:7/128",
        "::ffff:10.0.0.1, 10.0.0.1/32"
    })
    void whenRangeIsWritten_thenItIsShort(String text, String written) {
        assertThat(NetworkRange.of(text)).hasToString(written);
    }

    @ParameterizedTest
    @CsvSource({"fe80::1%eth0, true", "10.0.0.1, false", "not-an-address, false", "'', false"})
    void whenListHasNetworks_thenOnlyTheirAddressesAreAllowed(String address, boolean allowed) {
        assertThat(NetworkRange.allows(List.of(NetworkRange.of("fe80::/10")), address))
                .isEqualTo(allowed);
        assertThat(NetworkRange.allows(List.of(), address)).isTrue();
    }

    @Test
    void whenHostBitsAreSet_thenBothMeaningsAreSuggested() {
        assertThatThrownBy(() -> NetworkRange.of("10.1.2.3/8"))
                .hasMessage("10.1.2.3/8 is inside a range. Use 10.0.0.0/8 for the range or 10.1.2.3 for the address");
        assertThatThrownBy(() -> NetworkRange.of("2001:db8::1/64")).hasMessageContaining("/64 for the range");
    }

    @Test
    void whenRangesShareAddresses_thenTheyOverlap() {
        NetworkRange wide = NetworkRange.of("10.0.0.0/8");

        assertThat(wide.overlaps(NetworkRange.of("10.1.0.0/16"))).isTrue();
        assertThat(NetworkRange.of("10.1.0.0/16").overlaps(wide)).isTrue();
        assertThat(wide.overlaps(NetworkRange.of("11.0.0.0/8"))).isFalse();
        assertThat(wide.overlaps(NetworkRange.of("::/0"))).isFalse();
    }
}
