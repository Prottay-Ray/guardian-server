package io.github.prottayray.guardian.server.support;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.ValidationIssue;
import io.github.prottayray.guardian.server.model.ValidationReport;
import java.util.regex.Pattern;
import java.util.stream.Stream;

// People read the messages in the console, which has words for all values.
public final class Wording {

    private static final Pattern VALUE_OR_TECHNOLOGY =
            Pattern.compile("CLIENT|SERVER|INITIALIZE|COOKIE_|IDENTIFIER_ONLY|[Cc]ookie|Redis");

    private Wording() {}

    public static ValidationReport check(ValidationReport report) {
        assertThat(Stream.concat(report.errors().stream(), report.warnings().stream()))
                .extracting(ValidationIssue::message)
                .noneMatch(message -> VALUE_OR_TECHNOLOGY.matcher(message).find());
        return report;
    }
}
