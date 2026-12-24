package com.kniazkov.war.architecture;

import com.kniazkov.war.core.view.PlayerPosition;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.core.domain.AccessTarget.Predicates.declaredIn;
import static com.tngtech.archunit.core.domain.JavaAccess.Predicates.target;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Границы компонентов проверяем по скомпилированным классам приложения.
 */
final class ArchitectureTest {
    private static final String ROOT = "com.kniazkov.war";
    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages(ROOT);

    @Test
    void dependenciesFollowTheDesign() {
        layeredArchitecture().consideringOnlyDependenciesInLayers()
                .layer("core").definedBy(ROOT + ".core..")
                .optionalLayer("rules").definedBy(ROOT + ".rules..")
                .optionalLayer("engine").definedBy(ROOT + ".engine..")
                .optionalLayer("session").definedBy(ROOT + ".session..")
                .optionalLayer("generation").definedBy(ROOT + ".generation..")
                .layer("ai").definedBy(ROOT + ".ai..")
                .optionalLayer("ui").definedBy(ROOT + ".ui..")
                .optionalLayer("storage").definedBy(ROOT + ".storage..")
                .layer("app").definedBy(ROOT + ".app..")
                .whereLayer("core").mayNotAccessAnyLayer()
                .whereLayer("rules").mayOnlyAccessLayers("core")
                .whereLayer("engine").mayOnlyAccessLayers("core", "rules")
                .whereLayer("session").mayOnlyAccessLayers("core", "engine")
                .whereLayer("generation").mayOnlyAccessLayers("core", "rules")
                .whereLayer("ai").mayOnlyAccessLayers("core", "rules")
                .whereLayer("ui").mayOnlyAccessLayers("core")
                .whereLayer("storage").mayOnlyAccessLayers("session")
                .whereLayer("app").mayNotBeAccessedByAnyLayer()
                .ensureAllClassesAreContainedInArchitecture()
                .check(CLASSES);
    }

    @Test
    void packagesAreAcyclic() {
        slices().matching(ROOT + ".(**)").should().beFreeOfCycles().check(CLASSES);
    }

    @Test
    void playersCannotReadTheGeneratedWorld() {
        noClasses().that().resideInAnyPackage("..ui..", "..ai..")
                .should().dependOnClassesThat().resideInAnyPackage(ROOT + ".core.setup..")
                .check(CLASSES);
    }

    @Test
    void onlyTheSessionCreatesPlayerPositions() {
        noClasses().that().resideOutsideOfPackage(ROOT + ".session..")
                .should().callConstructorWhere(target(declaredIn(PlayerPosition.class)))
                .check(CLASSES);
    }

    @Test
    void calculationsStayIndependentOfDesktopAndFileSystem() {
        noClasses().that().resideInAnyPackage("..core..", "..rules..", "..engine..", "..ai..", "..generation..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("java.awt..", "javax.swing..", "javafx..", "java.nio.file..", "javax.sound..")
                .check(CLASSES);
    }
}
