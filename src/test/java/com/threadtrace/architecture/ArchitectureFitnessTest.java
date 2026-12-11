package com.threadtrace.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Architecture fitness functions (lesson 21-22): the layering of the modular monolith is executable, so the build
 * fails when someone breaks it. Each rule is listed in docs/architecture/fitness-functions.md.
 */
@AnalyzeClasses(packages = "com.threadtrace", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureFitnessTest {

    @ArchTest
    static final ArchRule domainIsFrameworkFree = noClasses().that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta..", "..infra..",
                    "..application..")
            .allowEmptyShould(true)
            .because("domain code is plain Java (hexagonal core)");

    @ArchTest
    static final ArchRule applicationDoesNotKnowTheWeb = noClasses().that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAPackage("..infra.web..")
            .because("use cases must not depend on controllers");

    @ArchTest
    static final ArchRule controllersDoNotTouchJdbc = noClasses().that().resideInAPackage("..infra.web..")
            .should().dependOnClassesThat().resideInAPackage("..infra.jdbc..")
            .because("controllers go through application services");

    @ArchTest
    static final ArchRule noFieldInjection = noClasses().should().dependOnClassesThat()
            .haveFullyQualifiedName("org.springframework.beans.factory.annotation.Autowired")
            .because("constructor injection only");

    @ArchTest
    static final ArchRule publicViewIsSeparateFromBrandAndAuditorViews = noClasses()
            .that().haveSimpleName("PublicPassportView")
            .should().dependOnClassesThat().haveSimpleNameContaining("BrandPassportView")
            .orShould().dependOnClassesThat().haveSimpleNameContaining("AuditorPassportView")
            .because("the public DTO has no path to confidential data");

    @ArchTest
    static final ArchRule lotKnowsNothingAboutFootprintOrPassports = noClasses().that().resideInAPackage("com.threadtrace.lot..")
            .should().dependOnClassesThat().resideInAnyPackage("com.threadtrace.footprint..", "com.threadtrace.passport..",
                    "com.threadtrace.claims..", "com.threadtrace.audit..", "com.threadtrace.importer..")
            .because("the lineage core is extended by listening to its events, not by editing it (QA5)");

    @ArchTest
    static final ArchRule passportsDoNotSitInsideTheLotCore = noClasses().that().resideInAPackage("com.threadtrace.massbalance..")
            .should().dependOnClassesThat().resideInAnyPackage("com.threadtrace.passport..", "com.threadtrace.lot..")
            .because("the mass-balance policy is a pure rule");

    @ArchTest
    static final ArchRule modulesHaveNoCycles = slices().matching("com.threadtrace.(*)..").should().beFreeOfCycles()
            .because("a modular monolith can only be split later if modules form a DAG");
}
