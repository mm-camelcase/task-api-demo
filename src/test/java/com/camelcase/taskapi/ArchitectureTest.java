package com.camelcase.taskapi;

import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * The layering rules from AGENTS.md, as a test. ArchUnit reads the compiled production classes.
 * Test classes are left out.
 *
 * <pre>
 * controller -> service -> repository -> model.entity
 *                  |
 *                  +-> mapper -> model, model.entity
 * </pre>
 *
 * If a rule fails, fix the code and leave the rule alone. A real change to the layers is a change
 * to this file and to AGENTS.md in the same pull request, with the reason.
 */
@AnalyzeClasses(packages = ArchitectureTest.BASE, importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    static final String BASE = "com.camelcase.taskapi";

    // Every package under BASE is in one layer. BASE itself is left out: it holds only the main class.
    // A class in a new package fails this rule until the package is added to a layer below.
    @ArchTest
    static final ArchRule layers_depend_in_one_direction = layeredArchitecture()
            .consideringOnlyDependenciesInAnyPackage(BASE + "..")

            .layer("Controller").definedBy(BASE + ".controller..")
            .layer("Generated API").definedBy(BASE + ".api..")
            .layer("Security").definedBy(BASE + ".security..")
            .layer("Service").definedBy(BASE + ".service..")
            .layer("Mapper").definedBy(BASE + ".mapper..")
            .layer("Repository").definedBy(BASE + ".repository..")
            .layer("Exception").definedBy(BASE + ".exception..")
            // The generated request and response classes in `model` itself, and the login request.
            .layer("API model").definedBy(BASE + ".model", BASE + ".dto..")
            // The JPA classes.
            .layer("Entity").definedBy(BASE + ".model.entity..")
            .ensureAllClassesAreContainedInArchitectureIgnoring(BASE)

            .whereLayer("Controller").mayNotBeAccessedByAnyLayer()
            .whereLayer("Generated API").mayOnlyBeAccessedByLayers("Controller")
            .whereLayer("Security").mayOnlyBeAccessedByLayers("Controller")
            .whereLayer("Service").mayOnlyBeAccessedByLayers("Controller")
            .whereLayer("Mapper").mayOnlyBeAccessedByLayers("Service")
            .whereLayer("Repository").mayOnlyBeAccessedByLayers("Service")
            .whereLayer("Entity").mayOnlyBeAccessedByLayers("Service", "Mapper", "Repository")
            .whereLayer("Exception").mayOnlyBeAccessedByLayers("Controller", "Service")

            // The bottom of the stack. These two use nothing else in this repo.
            .whereLayer("API model").mayNotAccessAnyLayer()
            .whereLayer("Entity").mayNotAccessAnyLayer()

            .because("a request goes one way: controller -> service -> repository. "
                    + "To fix a failure, move the code into the layer that owns the job, or call the layer "
                    + "below through the layer in between. A controller takes and returns the generated "
                    + "classes in `model` and never a class from `model.entity`: convert in TaskService "
                    + "with TaskMapper. Models and entities hold data and call nothing else in this repo. "
                    + "A class in a new package is not in any layer: put it in an existing package, or add "
                    + "the new package to a layer in ArchitectureTest");

    @ArchTest
    static final ArchRule packages_have_no_cycles = slices()
            .matching(BASE + ".(**)")
            .should().beFreeOfCycles()
            .because("two packages that use each other cannot be changed or tested apart. "
                    + "To fix a failure, move the shared type down into the package that both can use, "
                    + "or pass a value in and stop calling back up");
}
