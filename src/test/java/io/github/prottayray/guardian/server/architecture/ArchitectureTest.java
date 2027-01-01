package io.github.prottayray.guardian.server.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.conditions.ArchConditions;
import io.github.prottayray.guardian.server.GuardianServerApplication;
import io.github.prottayray.guardian.server.exception.DataFailures;
import io.github.prottayray.guardian.server.exception.ProblemDetails;
import io.github.prottayray.guardian.server.service.AgentAuditService;
import io.github.prottayray.guardian.server.service.AgentDraftService;
import io.github.prottayray.guardian.server.service.AgentExplanationService;
import io.github.prottayray.guardian.server.service.AgentOverviewService;
import io.github.prottayray.guardian.server.service.AgentPublicationService;
import io.github.prottayray.guardian.server.service.ExpressionWorkService;
import io.github.prottayray.guardian.server.service.MeterService;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.MappedSuperclass;
import jakarta.servlet.Filter;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

class ArchitectureTest {

    private static final String ROOT = GuardianServerApplication.class.getPackageName();
    private static final String[] LAYERS = {
        "config",
        "constant",
        "controller",
        "entity",
        "enums",
        "exception",
        "filter",
        "mapper",
        "mcp",
        "model",
        "properties",
        "repository",
        "requestdto",
        "responsedto",
        "security",
        "service",
        "trial",
        "util",
        "validator"
    };
    // Only the folder with this class, which has no tests, whatever the build folder is called.
    private static final JavaClasses PRODUCTION_CODE = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_PACKAGE_INFOS)
            .importUrl(GuardianServerApplication.class
                    .getProtectionDomain()
                    .getCodeSource()
                    .getLocation());

    @Test
    void whenClassIsAdded_thenItBelongsToKnownLayer() {
        classes()
                .that()
                .doNotBelongToAnyOf(GuardianServerApplication.class)
                .should()
                .resideInAnyPackage(packagesOf(LAYERS))
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassIsController_thenItContainsOnlyEndpoints() {
        classes()
                .that()
                .resideInAPackage(packageOf("controller"))
                .should()
                .beAnnotatedWith(RestController.class)
                .andShould()
                .haveSimpleNameEndingWith("Controller")
                .andShould()
                .beTopLevelClasses()
                .check(PRODUCTION_CODE);
        methods()
                .that()
                .areDeclaredInClassesThat()
                .resideInAPackage(packageOf("controller"))
                .should()
                .beMetaAnnotatedWith(RequestMapping.class)
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassHandlesEndpoints_thenItIsInControllerLayer() {
        classes()
                .that()
                .areMetaAnnotatedWith(RestController.class)
                .should()
                .resideInAPackage(packageOf("controller"))
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenControllerNeedsData_thenItUsesServices() {
        noClasses()
                .that()
                .resideInAPackage(packageOf("controller"))
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(packagesOf("repository", "entity", "mapper", "validator"))
                .check(PRODUCTION_CODE);
        noClasses()
                .that()
                .resideOutsideOfPackage(packageOf("controller"))
                .should()
                .dependOnClassesThat()
                .resideInAPackage(packageOf("controller"))
                .check(PRODUCTION_CODE);
    }

    // The tools of coding agents must not find a way around what these services check.
    @Test
    void whenToolNeedsData_thenItUsesServicesForAgents() {
        noClasses()
                .that()
                .resideInAPackage(packageOf("mcp"))
                .should()
                .dependOnClassesThat(resideInAnyPackage(packagesOf("service", "repository", "entity", "security"))
                        .and(not(belongToAnyOf(
                                AgentAuditService.class,
                                AgentDraftService.class,
                                AgentExplanationService.class,
                                AgentOverviewService.class,
                                AgentPublicationService.class,
                                ExpressionWorkService.class,
                                MeterService.class))))
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassIsService_thenItIsAnnotated() {
        classes()
                .that()
                .resideInAPackage(packageOf("service"))
                .and()
                .areNotInterfaces()
                .should()
                .beAnnotatedWith(Service.class)
                .check(PRODUCTION_CODE);
        noClasses()
                .that()
                .resideInAPackage(packageOf("service"))
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(packagesOf("filter", "security", "config"))
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassIsRepository_thenOnlyServicesAndSecurityUseIt() {
        classes()
                .that()
                .resideInAPackage(packageOf("repository"))
                .should()
                .haveSimpleNameEndingWith("Repository")
                .andShould(beRepository())
                .check(PRODUCTION_CODE);
        noClasses()
                .that()
                .resideOutsideOfPackages(packagesOf("repository", "service", "security"))
                .should()
                .dependOnClassesThat()
                .resideInAPackage(packageOf("repository"))
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassIsEntity_thenItIsMappedAndHasNoSetters() {
        classes()
                .that()
                .resideInAPackage(packageOf("entity"))
                .and()
                .areTopLevelClasses()
                .should()
                .beAnnotatedWith(Entity.class)
                .orShould()
                .beAnnotatedWith(MappedSuperclass.class)
                .orShould()
                .beAnnotatedWith(Embeddable.class)
                .check(PRODUCTION_CODE);
        noMethods()
                .that()
                .areDeclaredInClassesThat()
                .resideInAPackage(packageOf("entity"))
                .should()
                .haveNameMatching("set[A-Z].*")
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassIsDto_thenItIsRecordNamedAfterItsDirection() {
        classes()
                .that()
                .resideInAPackage(packageOf("requestdto"))
                .should()
                .beRecords()
                .andShould()
                .haveSimpleNameEndingWith("Request")
                .check(PRODUCTION_CODE);
        classes()
                .that()
                .resideInAPackage(packageOf("responsedto"))
                .should()
                .beRecords()
                .andShould()
                .haveSimpleNameEndingWith("Response")
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassIsInEnums_thenItIsEnum() {
        classes().that().resideInAPackage(packageOf("enums")).should().beEnums().check(PRODUCTION_CODE);
    }

    @Test
    void whenClassIsInConfig_thenItIsSpringConfiguration() {
        classes()
                .that()
                .resideInAPackage(packageOf("config"))
                .and()
                .areTopLevelClasses()
                .should()
                .beAnnotatedWith(Configuration.class)
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassIsInProperties_thenItBindsConfiguration() {
        classes()
                .that()
                .resideInAPackage(packageOf("properties"))
                .and()
                .areTopLevelClasses()
                .should()
                .beAnnotatedWith(ConfigurationProperties.class)
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassIsInFilter_thenItIsServletFilter() {
        classes()
                .that()
                .resideInAPackage(packageOf("filter"))
                .should()
                .beAssignableTo(Filter.class)
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassIsInMapper_thenItIsNamedMapper() {
        classes()
                .that()
                .resideInAPackage(packageOf("mapper"))
                .should()
                .haveSimpleNameEndingWith("Mapper")
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassIsInException_thenItIsExceptionOrTranslatesOne() {
        classes()
                .that()
                .resideInAPackage(packageOf("exception"))
                .should()
                .beAssignableTo(Throwable.class)
                .orShould()
                .beAnnotatedWith(RestControllerAdvice.class)
                .orShould()
                .be(ProblemDetails.class)
                .orShould()
                .be(DataFailures.class)
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassHoldsConstants_thenItHasNoBehaviour() {
        noMethods()
                .that()
                .areDeclaredInClassesThat()
                .resideInAPackage(packageOf("constant"))
                .should()
                .bePublic()
                .orShould()
                .bePackagePrivate()
                .allowEmptyShould(true)
                .check(PRODUCTION_CODE);
        fields().that()
                .areDeclaredInClassesThat()
                .resideInAnyPackage(packagesOf("constant", "util"))
                .should()
                .beStatic()
                .andShould()
                .beFinal()
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenClassIsInLowerLayer_thenItDoesNotDependOnHigherLayers() {
        noClasses()
                .that()
                .resideInAnyPackage(packagesOf("constant", "enums", "model", "util"))
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(packagesOf(
                        "config",
                        "controller",
                        "entity",
                        "filter",
                        "mapper",
                        "repository",
                        "requestdto",
                        "responsedto",
                        "security",
                        "service",
                        "validator"))
                .check(PRODUCTION_CODE);
    }

    // Requests that somebody tries can contain personal data and secrets, so nothing there may store or log them.
    @Test
    void whenRequestIsTried_thenNothingCanKeepIt() {
        noClasses()
                .that()
                .resideInAPackage(packageOf("trial"))
                .should()
                .dependOnClassesThat(resideInAnyPackage(packagesOf("entity", "repository", "service"))
                        .or(assignableTo(Logger.class)))
                .check(PRODUCTION_CODE);
    }

    @Test
    void whenLayersDependOnEachOther_thenThereAreNoCycles() {
        slices().matching(ROOT + ".(*)..").should().beFreeOfCycles().check(PRODUCTION_CODE);
    }

    @Test
    void whenClassHasBehaviourWorthTracing_thenItHasLogger() {
        classes()
                .that(resideInAnyPackage(packagesOf("filter", "service"))
                        .or(describe("are Redis or JDBC repositories", type -> type.isAnnotatedWith(Repository.class))))
                .and()
                .areNotInterfaces()
                .should()
                .dependOnClassesThat()
                .areAssignableTo(Logger.class)
                .check(PRODUCTION_CODE);
        fields().that()
                .haveRawType(Logger.class)
                .should()
                .haveName("log")
                .andShould()
                .haveModifier(JavaModifier.PRIVATE)
                .check(PRODUCTION_CODE);
    }

    private static ArchCondition<JavaClass> beRepository() {
        DescribedPredicate<JavaClass> isRepository = describe(
                "a Spring Data interface or annotated with @Repository",
                type -> type.isAnnotatedWith(Repository.class)
                        || type.isAssignableTo(org.springframework.data.repository.Repository.class));
        return ArchConditions.be(isRepository);
    }

    private static String packageOf(String layer) {
        return ROOT + "." + layer;
    }

    private static String[] packagesOf(String... layers) {
        return Stream.of(layers).map(ArchitectureTest::packageOf).toArray(String[]::new);
    }
}
