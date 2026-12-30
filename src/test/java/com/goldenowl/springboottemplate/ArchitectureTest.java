package com.goldenowl.springboottemplate;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RestController;

/**
 * Package-by-feature rules from {@code .agents/rules/architecture.mdc}, enforced. A failure names
 * the offending class and dependency; fix the code, do not loosen the rule.
 */
class ArchitectureTest {

  private static final String ROOT = "com.goldenowl.springboottemplate";

  private static final String APP = ROOT + ".app..";

  private static final String[] FEATURES = {
    ROOT + ".auth..", ROOT + ".user..", ROOT + ".article..", ROOT + ".email.."
  };

  private static JavaClasses classes;

  @BeforeAll
  static void importClasses() {
    classes =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(ROOT);
  }

  @Test
  void appIsSharedKernel_doesNotDependOnFeatures() {
    noClasses()
        .that()
        .resideInAPackage(APP)
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(FEATURES)
        .check(classes);
  }

  /** Dependencies between top-level packages only point one way (auth → user → email). */
  @Test
  void topLevelPackagesAreFreeOfCycles() {
    slices().matching(ROOT + ".(*)..").should().beFreeOfCycles().check(classes);
  }

  @Test
  void emailIsLeaf_doesNotDependOnOtherFeatures() {
    noClasses()
        .that()
        .resideInAPackage(ROOT + ".email..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(ROOT + ".auth..", ROOT + ".user..", ROOT + ".article..")
        .check(classes);
  }

  /** The reference sample is cloned, never imported: new features must not lean on it. */
  @Test
  void nothingDependsOnArticle() {
    noClasses()
        .that()
        .resideOutsideOfPackage(ROOT + ".article..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage(ROOT + ".article..")
        .check(classes);
  }

  @Test
  void controllers_doNotUseRepositoriesOrEntities() {
    noClasses()
        .that()
        .resideInAPackage("..controller..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("..repository..", "..entity..")
        .check(classes);
  }

  @Test
  void controllersAndServiceImpls_arePackagePrivate() {
    classes().that().areAnnotatedWith(RestController.class).should().notBePublic().check(classes);
    classes()
        .that()
        .resideInAPackage("..service.impl..")
        .and()
        .areTopLevelClasses()
        .should()
        .notBePublic()
        .check(classes);
  }

  @Test
  void constructorInjectionOnly() {
    noFields().should().beAnnotatedWith(Autowired.class).check(classes);
  }

  @Test
  void slf4jOnly() {
    NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS.check(classes);
    NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING.check(classes);
  }
}
