package io.github.prottayray.guardian.server.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;
import org.junit.platform.commons.annotation.Testable;

class TestNamingTest {

    @Test
    void whenTestIsWritten_thenItsNameStatesConditionAndOutcome() {
        methods()
                .that()
                .areMetaAnnotatedWith(Testable.class)
                .should()
                .haveNameMatching("when[A-Z][a-zA-Z0-9]*_then[A-Z][a-zA-Z0-9]*")
                .check(new ClassFileImporter()
                        .importUrl(TestNamingTest.class
                                .getProtectionDomain()
                                .getCodeSource()
                                .getLocation()));
    }
}
