package dev.kevin.ruc.architecture;

import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.lang.ArchRule;
import dev.kevin.ruc.application.port.out.PadronPort;

import java.util.Set;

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
    private static final String SOAP = "dev.kevin.ruc.infrastructure.soap..";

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

    // T-07 / INV-08 / R-18 / R-19 (ADR-002, plan §4): solo infrastructure/soap conoce al padrón.
    // (a) Toda implementación de PadronPort vive en infrastructure/soap. Deliberadamente SIN
    // allowEmptyShould: la regla también exige que el adaptador exista (roja mientras no exista).
    @ArchTest
    static final ArchRule solo_soap_implementa_padron_port = classes()
        .that().implement(PadronPort.class)
        .should().resideInAPackage(SOAP)
        .because("INV-08/R-18/R-19 (ADR-002, T-07): solo infrastructure/soap adapta al padrón");

    // (b) Camel, el cliente HTTP del JDK y el parseo XML solo se usan dentro de infrastructure/soap
    // (cierra el hueco de la regla de domain, que permite "java.." incluido java.net.http).
    // H-2 (ETAPA=A): se amplía con org.springframework.web.client.. (p. ej. RestClient fuera de soap).
    @ArchTest
    static final ArchRule camel_http_y_xml_solo_en_soap = noClasses()
        .that().resideOutsideOfPackage(SOAP)
        .should().dependOnClassesThat().resideInAnyPackage(
            "org.apache.camel..", "java.net.http..", "javax.xml..", "jakarta.xml..",
            "org.w3c.dom..", "org.xml.sax..", "org.springframework.web.client..")
        .because("INV-08/R-19 (ADR-002, plan §4): la adaptación SOAP/XML y el HTTP al padrón solo viven en infrastructure/soap");

    // (c) H-2 (ETAPA=A): las APIs clásicas de HTTP del JDK tampoco se usan fuera de soap.
    // resideInAnyPackage solo matchea paquetes; estas tres clases van como predicado explícito
    // sobre el nombre fully-qualified de la clase dependida.
    private static final Set<String> CLIENTES_HTTP_JDK_CLASICOS = Set.of(
        "java.net.URL", "java.net.HttpURLConnection", "java.net.Socket");

    @ArchTest
    static final ArchRule clientes_http_jdk_clasicos_solo_en_soap = noClasses()
        .that().resideOutsideOfPackage(SOAP)
        .should().dependOnClassesThat(DescribedPredicate.describe(
            "java.net.URL / java.net.HttpURLConnection / java.net.Socket",
            clazz -> CLIENTES_HTTP_JDK_CLASICOS.contains(clazz.getName())))
        .because("INV-08/R-19 (ADR-002, plan §4, H-2 ETAPA=A): el HTTP al padrón solo se hace dentro de infrastructure/soap");

    /**
     * Permite que la regla se evalúe sin clases en el anillo durante la fase de esqueleto.
     * No debilita la regla: en cuanto existe una clase en el paquete, toda dependencia
     * prohibida la hace fallar.
     */
    private static ArchRule allowEmpty(ArchRule rule) {
        return rule.allowEmptyShould(true);
    }
}
