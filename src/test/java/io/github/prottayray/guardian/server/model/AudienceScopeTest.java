package io.github.prottayray.guardian.server.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AudienceScopeTest {

    // The whole environment is empty. The third and last columns are the other settings of the same flow.
    @ParameterizedTest
    @CsvSource({
        "'', '', '', '', true",
        "'', a, '', b, true",
        "a, '', a, '', true",
        "a b, '', b c, '', true",
        "a, '', b, '', false",
        "'', '', a, '', true",
        "'', a, a, '', false",
        "'', a, a b, '', true",
        "a, '', '', a, false",
        "a b, '', '', a, true"
    })
    void whenScopesHaveAudienceInCommon_thenTheyOverlap(
            String audiences, String own, String otherAudiences, String ownOfOther, boolean overlap) {
        AudienceScope first = scope(audiences, own);
        AudienceScope second = scope(otherAudiences, ownOfOther);

        assertThat(first.overlaps(second)).isEqualTo(overlap);
        assertThat(second.overlaps(first)).isEqualTo(overlap);
    }

    private static AudienceScope scope(String audiences, String ofOtherSettings) {
        return AudienceScope.of(split(audiences), List.of(split(audiences), split(ofOtherSettings)));
    }

    private static List<String> split(String audiences) {
        return audiences.isEmpty() ? List.of() : List.of(audiences.split(" "));
    }
}
