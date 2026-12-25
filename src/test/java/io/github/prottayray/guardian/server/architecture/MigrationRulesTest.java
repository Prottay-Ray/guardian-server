package io.github.prottayray.guardian.server.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/*
 * During an update, the previous release runs on the new schema. A migration must not take away what it uses. When a
 * statement is safe nevertheless, the line before it says why: "-- Safe for the previous release: ...".
 */
class MigrationRulesTest {

    private static final Path MIGRATIONS = Path.of("src/main/resources/db/migration");
    // The first release has all of these, so nothing earlier runs on them.
    private static final int LAST_WITHOUT_RULES = 17;
    private static final String REASON = "-- Safe for the previous release: ";
    private static final Pattern BREAKING = Pattern.compile(
            "\\bdrop (table|column|type|view|function)\\b|\\brename\\b|\\bset not null\\b|\\balter column \\w+ (set data )?type\\b"
                    + "|\\bdrop default\\b|\\badd column (if not exists )?\\w+ (?!.*\\bdefault\\b).*\\bnot null\\b"
                    + "|\\bcreate unique index\\b|\\badd constraint\\b(?!.*\\bnot valid\\b)");

    @Test
    void whenMigrationIsNew_thenPreviousReleaseCanStillRun() throws IOException {
        try (Stream<Path> files = Files.list(MIGRATIONS)) {
            assertThat(files.filter(file -> versionOf(file) > LAST_WITHOUT_RULES))
                    .isNotEmpty()
                    .allSatisfy(file -> assertThat(breakingStatements(Files.readString(file)))
                            .isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "ALTER TABLE flow DROP COLUMN name;",
                "ALTER TABLE flow RENAME COLUMN name TO title;",
                "ALTER TABLE flow ALTER COLUMN name TYPE TEXT;",
                "ALTER TABLE flow ALTER COLUMN description\n    SET NOT NULL;",
                "ALTER TABLE flow ADD COLUMN owner BIGINT NOT NULL;",
                "ALTER TABLE flow ADD CONSTRAINT named CHECK (name <> '');",
                "-- Not safe.\nDROP TABLE flow;"
            })
    void whenStatementTakesSomethingAway_thenItNeedsReason(String statement) {
        assertThat(breakingStatements("CREATE INDEX a ON b (c);\n" + statement)).hasSize(1);
        assertThat(breakingStatements(REASON + "no release ever used it\n" + statement))
                .isEmpty();
    }

    @Test
    void whenStatementOnlyAdds_thenItNeedsNoReason() {
        assertThat(breakingStatements("""
                        CREATE TABLE note (id BIGINT PRIMARY KEY, text TEXT NOT NULL);
                        ALTER TABLE flow ADD COLUMN owner BIGINT;
                        ALTER TABLE flow ADD COLUMN pinned BOOLEAN NOT NULL DEFAULT false;
                        """)).isEmpty();
    }

    private static List<String> breakingStatements(String migration) {
        return Stream.of(migration.split(";"))
                .filter(statement -> !statement.contains(REASON))
                .map(statement -> statement
                        .replaceAll("--[^\n]*", "")
                        .replaceAll("\\s+", " ")
                        .toLowerCase())
                .filter(statement -> BREAKING.matcher(statement).find())
                .toList();
    }

    private static int versionOf(Path file) {
        return Integer.parseInt(file.getFileName().toString().replaceFirst("V(\\d+)__.*", "$1"));
    }
}
