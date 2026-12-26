package io.github.prottayray.guardian.server.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class RejectionLogServiceTest {

    private final RejectionLogService rejections = new RejectionLogService();

    @Test
    void whenRejectionsRepeat_thenTheyAreOneLineAndThenTheirNumber(CapturedOutput output) {
        for (int request = 0; request < 1_000; request++) {
            rejections.record("signature mismatch", "10.0.0.7");
        }
        rejections.record("signature mismatch", "10.0.0.8");
        assertThat(lines(output)).isEqualTo(2);

        rejections.summarize();
        assertThat(output).contains("Rejected 999 more SDK requests from 10.0.0.7: signature mismatch");
        assertThat(lines(output)).isEqualTo(3);

        // It goes on, so there is no new line until the next summary.
        rejections.record("signature mismatch", "10.0.0.7");
        assertThat(lines(output)).isEqualTo(3);
        rejections.summarize();
        assertThat(output).contains("Rejected 1 more SDK requests from 10.0.0.7: signature mismatch");

        rejections.summarize();
        rejections.record("signature mismatch", "10.0.0.7");
        assertThat(lines(output)).isEqualTo(5);
    }

    @Test
    void whenThereAreVeryManyAddresses_thenLogStaysShort(CapturedOutput output) {
        for (int address = 0; address < 5_000; address++) {
            rejections.record("unknown or inactive service", "2001:db8::" + Integer.toHexString(address));
        }
        rejections.summarize();

        assertThat(output).contains("Rejected 4900 SDK requests from further addresses");
        assertThat(lines(output)).isEqualTo(101);
    }

    private static long lines(CapturedOutput output) {
        return output.getAll()
                .lines()
                .filter(line -> line.contains("Rejected "))
                .count();
    }
}
