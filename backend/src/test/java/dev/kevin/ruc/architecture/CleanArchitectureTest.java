package dev.kevin.ruc.architecture;

import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Regla de arquitectura {@code P-01} / {@code RNF-05} (ADR-001, plan §4).
 *
 * <p>Clean Architecture en tres anillos: {@code domain} → {@code application} →
 * {@code infrastructure}, con toda dependencia apuntando hacia adentro. El dominio y la
 * aplicación no conocen frameworks, transporte, persistencia ni mensajería.</p>
 *
 * <p>Solo se analizan las clases de producción ({@link DoNotIncludeTests}): los tests
 * viven en los mismos paquetes y sí importan JUnit/Spring, lo que no debe violar la regla.</p>
 *
 * <p>En el esqueleto (T-02) los paquetes {@code domain}/{@code application} aún están vacíos;
 * por eso cada regla permite "should" vacío ({@link #allowEmpty}). La regla se activa y muerde
 * en cuanto se añade la primera clase del anillo (T-05 en adelante).</p>
 */
@AnalyzeClasses(packages = "dev.kevin.ruc", importOptions = DoNotIncludeTests.class)
public class CleanArchitectureTest {

    private static final String DOMAIN = "dev.kevin.ruc.domain..";
    private static final String APPLICATION = "dev.kevin.ruc.application..";
    private static final String INFRASTRUCTURE = "dev.kevin.ruc.infrastructure..";

    /** Frameworks/transporte/persistencia/mensajería prohibidos fuera de `infrastructure`. */
    private static final String[] FRAMEWORKS = {
        "org.springframework..",
        "org.apache.camel..",
        "org.apache.kafka..",
        "io.lettuce..",
        "redis.clients..",
        "jakarta.persistence..",
        "java.sql..",
        "java.net.http..",
        "javax.xml..",
        "jakarta.xml..",
        "com.fasterxml.jackson..",
        "tools.jackson.."
    };

    // P-01 / RNF-05: `domain` solo puede depender de JDK (`java..`) y de `domain`
    // (bloquea `application`, `infrastructure`, Jackson 2/3 y cualquier framework).
    @ArchTest
    static final ArchRule domain_solo_depende_de_jdk_y_domain = allowEmpty(
        classes()
            .that().resideInAPackage(DOMAIN)
            .should().onlyDependOnClassesThat().resideInAnyPackage("java..", DOMAIN)
            .because("P-01/RNF-05: domain solo puede depender de JDK y de domain (ADR-001)"));

    // Clean Architecture: `application` no puede importar `infrastructure`.
    @ArchTest
    static final ArchRule application_no_importa_infrastructure = allowEmpty(
        noClasses()
            .that().resideInAPackage(APPLICATION)
            .should().dependOnClassesThat().resideInAPackage(INFRASTRUCTURE)
            .because("Clean Architecture: application no conoce infrastructure (ADR-001)"));

    // P-01: `application` tampoco depende de frameworks/detalles de infraestructura.
    @ArchTest
    static final ArchRule application_no_depende_de_frameworks = allowEmpty(
        noClasses()
            .that().resideInAPackage(APPLICATION)
            .should().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS)
            .because("P-01: application solo depende de domain y JDK (ADR-001)"));

    /**
     * Permite que la regla se evalúe sin clases en el anillo durante la fase de esqueleto.
     * No debilita la regla: en cuanto existe una clase en el paquete, toda dependencia
     * prohibida la hace fallar.
     */
    private static ArchRule allowEmpty(ArchRule rule) {
        return rule.allowEmptyShould(true);
    }
}
