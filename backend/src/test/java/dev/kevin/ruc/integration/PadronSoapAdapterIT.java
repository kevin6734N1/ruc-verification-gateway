package dev.kevin.ruc.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import dev.kevin.ruc.application.port.out.ResultadoPadron;
import dev.kevin.ruc.domain.model.Contribuyente;
import dev.kevin.ruc.domain.model.EstadoOperacion;
import dev.kevin.ruc.domain.model.Ruc;
import dev.kevin.ruc.infrastructure.soap.PadronSoapAdapter;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.impl.DefaultCamelContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * T-07 · *IT del adaptador SOAP del padrón (ADR-002) contra los stubs versionados de
 * {@code infra/wiremock/} (WireMock embebido con rootDirectory apuntando ahí; no se copian).
 * JUnit plano: {@link DefaultCamelContext} con el RouteBuilder del adaptador + WireMock en
 * puerto dinámico; el adaptador se instancia con baseUrl y timeout por constructor.
 * Sin Spring ni Testcontainers.
 */
@Tag("R-03")
@Tag("R-06")
@Tag("R-15")
@Tag("R-18")
@Tag("R-19")
class PadronSoapAdapterIT {

    /** SOAP_TIMEOUT_MS=3000 (DEC-P05): presupuesto total, conexión y lectura incluidas. */
    private static final Duration SOAP_TIMEOUT = Duration.ofMillis(3000);

    private static WireMockServer wireMock;
    private static DefaultCamelContext camel;
    private static PadronSoapAdapter adapter;

    @BeforeAll
    static void levantar() throws Exception {
        wireMock = new WireMockServer(options()
            .withRootDirectory(localizarStubsVersionados().toString())
            .dynamicPort());
        wireMock.start();
        camel = new DefaultCamelContext();
        adapter = new PadronSoapAdapter("http://127.0.0.1:" + wireMock.port(), SOAP_TIMEOUT);
        camel.addRoutes(adapter);
        camel.start();
    }

    @AfterAll
    static void bajar() throws Exception {
        if (camel != null) {
            camel.stop();
        }
        if (wireMock != null) {
            wireMock.stop();
        }
    }

    @Test
    void R_19_laRutaDirectConsultarPadronExisteTrasArrancarElContexto() throws Exception {
        // H-1 (ETAPA=A): ADR-002 nombra direct:consultarPadron como mecanismo obligatorio.
        // Contexto propio para que el assert no dependa del orden de los tests: el ProducerTemplate
        // del test conductual también registra el endpoint en el contexto compartido.
        DefaultCamelContext contexto = new DefaultCamelContext();
        try {
            contexto.addRoutes(new PadronSoapAdapter("http://127.0.0.1:1", SOAP_TIMEOUT));
            contexto.start();
            // hasEndpoint devuelve el Endpoint registrado o null (no lo crea): en ROJO es null.
            assertThat(contexto.hasEndpoint("direct:consultarPadron")).isNotNull();
        } finally {
            contexto.stop();
        }
    }

    @Test
    void R_03_R_19_laRutaDirectConsultarPadronClasificaOkConLosSieteCampos() {
        // H-1 (ETAPA=A): test conductual de la ruta — se envía el body SOAP por ProducerTemplate
        // y la ruta hace HTTP + parse + clasificación (consultar() delegará en ella en VERDE).
        String envelope = """
            <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:serv="http://service.consultaruc.registro.servicio2.sunat.gob.pe">
              <soapenv:Body>
                <serv:getDatosPrincipales>
                  <serv:ddp_numruc>20000000001</serv:ddp_numruc>
                </serv:getDatosPrincipales>
              </soapenv:Body>
            </soapenv:Envelope>
            """;
        ProducerTemplate template = camel.createProducerTemplate();

        ResultadoPadron resultado = template.requestBody(
            "direct:consultarPadron", envelope, ResultadoPadron.class);

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.OK);
        assertThat(resultado.contribuyente()).isEqualTo(new Contribuyente(
            "20000000001",
            "EMPRESA PRUEBA NORMAL SAC",
            "ACTIVO",
            "HABIDO",
            "PERSONA JURIDICA",
            "150101",
            "AV. PRUEBA 123"));
    }

    @Test
    void R_03_R_19_normalMapeaLosSieteCamposDecP01EIgnoraLosDdpExtra() {
        ResultadoPadron resultado = adapter.consultar(new Ruc("20000000001"));

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.OK);
        // Igualdad exacta sobre el record de 7 campos: los ddp_* extra del XML
        // (ddp_telefonos, ddp_actividad) no deben aparecer ni romper el mapeo (DEC-P01).
        assertThat(resultado.contribuyente()).isEqualTo(new Contribuyente(
            "20000000001",
            "EMPRESA PRUEBA NORMAL SAC",
            "ACTIVO",
            "HABIDO",
            "PERSONA JURIDICA",
            "150101",
            "AV. PRUEBA 123"));
    }

    @Test
    void R_15_inexistenteConRespuestaVaciaClasificaNotFoundSinContribuyente() {
        ResultadoPadron resultado = adapter.consultar(new Ruc("20000000002"));

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.NOT_FOUND);
        assertThat(resultado.contribuyente()).isNull();
    }

    @Test
    void R_06_lentoClasificaTimeoutDentroDelPresupuestoConUnaSolaPeticion() {
        long inicioNs = System.nanoTime();
        ResultadoPadron resultado = adapter.consultar(new Ruc("20000000003"));
        long transcurridoMs = (System.nanoTime() - inicioNs) / 1_000_000;

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.TIMEOUT);
        assertThat(resultado.contribuyente()).isNull();
        // El stub demora 5000 ms y el presupuesto es 3000 ms: la llamada no puede fallar
        // rápido (>= 2000 ms) ni superar el presupuesto + margen razonable (< 4500 ms).
        assertThat(transcurridoMs).isBetween(2000L, 4500L);
        // Sin reintentos Camel ni del cliente: una sola petición al stub (request journal).
        assertThat(peticionesAlStub("20000000003")).isEqualTo(1);
    }

    @Test
    void R_06_http500ConSoapFaultClasificaErrorProveedor() {
        ResultadoPadron resultado = adapter.consultar(new Ruc("20000000004"));

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.ERROR_PROVEEDOR);
        assertThat(resultado.contribuyente()).isNull();
    }

    @Test
    void R_06_xmlRotoClasificaErrorProveedor() {
        ResultadoPadron resultado = adapter.consultar(new Ruc("20000000005"));

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.ERROR_PROVEEDOR);
        assertThat(resultado.contribuyente()).isNull();
    }

    @Test
    void R_06_campoObligatorioAusenteClasificaErrorProveedor() {
        // XML válido pero sin ddp_ubigeo (campo obligatorio DEC-P01): no es NOT_FOUND.
        ResultadoPadron resultado = adapter.consultar(new Ruc("20000000006"));

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.ERROR_PROVEEDOR);
        assertThat(resultado.contribuyente()).isNull();
    }

    @Test
    void R_06_antiXxeRechazaDoctypeYEntidadExternaSinFiltrarContenido() throws IOException {
        // Stub ad-hoc del propio test (no toca los stubs versionados de infra/). La entidad
        // externa apunta a un archivo real con un marcador: si el parser no estuviera
        // protegido, resolvería &xxe; y el resultado sería OK con el marcador filtrado en
        // razonSocial; con disallow-doctype-decl debe rechazarse -> ERROR_PROVEEDOR.
        Path marcador = Files.createTempFile("padron-xxe-marker", ".txt");
        try {
            Files.writeString(marcador, "XXE-LEAK-12345");
            // H-3 (ETAPA=A): el URI se escapa al interpolarlo en el literal XML.
            String entidadUri = escaparAtributoXml(marcador.toUri().toString());
            wireMock.stubFor(post(anyUrl())
                .withRequestBody(containing("getDatosPrincipales"))
                .withRequestBody(containing("20000000009"))
                .willReturn(aResponse()
                    .withStatus(200)
                    .withHeader("Content-Type", "text/xml;charset=UTF-8")
                    .withBody("""
                        <!DOCTYPE soapenv:Envelope [<!ENTITY xxe SYSTEM "%s">]>
                        <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:serv="http://service.consultaruc.registro.servicio2.sunat.gob.pe">
                          <soapenv:Body>
                            <serv:getDatosPrincipalesResponse>
                              <serv:ddp_numruc>20000000009</serv:ddp_numruc>
                              <serv:ddp_nombre>&xxe;</serv:ddp_nombre>
                              <serv:desc_estado>ACTIVO</serv:desc_estado>
                              <serv:desc_flag22>HABIDO</serv:desc_flag22>
                              <serv:desc_tpoemp>PERSONA JURIDICA</serv:desc_tpoemp>
                              <serv:ddp_ubigeo>150101</serv:ddp_ubigeo>
                              <serv:desc_tipvia>AV.</serv:desc_tipvia>
                              <serv:ddp_nomvia>XXE 000</serv:ddp_nomvia>
                            </serv:getDatosPrincipalesResponse>
                          </soapenv:Body>
                        </soapenv:Envelope>
                        """.formatted(entidadUri))));

            ResultadoPadron resultado = adapter.consultar(new Ruc("20000000009"));

            assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.ERROR_PROVEEDOR);
            assertThat(resultado.contribuyente()).isNull();
        } finally {
            // H-3 (ETAPA=A): el archivo temporal se borra siempre, también si el test falla.
            Files.deleteIfExists(marcador);
        }
    }

    @Test
    void R_06_antiXxeRechazaDoctypeAunqueNoHayaEntidadExterna() {
        // H-3 (ETAPA=A): disallow-doctype-decl rechaza cualquier DOCTYPE, también sin entidades
        // externas; un DOCTYPE "inofensivo" no debe terminar en OK con los 7 campos mapeados.
        wireMock.stubFor(post(anyUrl())
            .withRequestBody(containing("getDatosPrincipales"))
            .withRequestBody(containing("20000000010"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "text/xml;charset=UTF-8")
                .withBody("""
                    <!DOCTYPE soapenv:Envelope>
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:serv="http://service.consultaruc.registro.servicio2.sunat.gob.pe">
                      <soapenv:Body>
                        <serv:getDatosPrincipalesResponse>
                          <serv:ddp_numruc>20000000010</serv:ddp_numruc>
                          <serv:ddp_nombre>EMPRESA DOCTYPE SAC</serv:ddp_nombre>
                          <serv:desc_estado>ACTIVO</serv:desc_estado>
                          <serv:desc_flag22>HABIDO</serv:desc_flag22>
                          <serv:desc_tpoemp>PERSONA JURIDICA</serv:desc_tpoemp>
                          <serv:ddp_ubigeo>150101</serv:ddp_ubigeo>
                          <serv:desc_tipvia>AV.</serv:desc_tipvia>
                          <serv:ddp_nomvia>DOCTYPE 000</serv:ddp_nomvia>
                        </serv:getDatosPrincipalesResponse>
                      </soapenv:Body>
                    </soapenv:Envelope>
                    """)));

        ResultadoPadron resultado = adapter.consultar(new Ruc("20000000010"));

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.ERROR_PROVEEDOR);
        assertThat(resultado.contribuyente()).isNull();
    }

    @Test
    void R_06_respuestaConDdpNumrucDistintoAlSolicitadoClasificaErrorProveedor() {
        // H-1 (atacante-producto, bloqueante): stub ad-hoc del propio test (mismo patrón que
        // anti-XXE; RUC 20000000011 no colisiona con los versionados ni con ...009/...010) que
        // responde 200 con los 7 campos pero ddp_numruc DISTINTO al solicitado (espejo roto,
        // caché intermedia o XML trocado). Sin contraste, el adaptador devolvería OK con
        // identidad mezclada y el servicio envenenaría la caché bajo la clave equivocada.
        wireMock.stubFor(post(anyUrl())
            .withRequestBody(containing("getDatosPrincipales"))
            .withRequestBody(containing("20000000011"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "text/xml;charset=UTF-8")
                .withBody("""
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:serv="http://service.consultaruc.registro.servicio2.sunat.gob.pe">
                      <soapenv:Body>
                        <serv:getDatosPrincipalesResponse>
                          <serv:ddp_numruc>20000000099</serv:ddp_numruc>
                          <serv:ddp_nombre>EMPRESA DE OTRO RUC SAC</serv:ddp_nombre>
                          <serv:desc_estado>ACTIVO</serv:desc_estado>
                          <serv:desc_flag22>HABIDO</serv:desc_flag22>
                          <serv:desc_tpoemp>PERSONA JURIDICA</serv:desc_tpoemp>
                          <serv:ddp_ubigeo>150101</serv:ddp_ubigeo>
                          <serv:desc_tipvia>AV.</serv:desc_tipvia>
                          <serv:ddp_nomvia>OTRO RUC 999</serv:ddp_nomvia>
                        </serv:getDatosPrincipalesResponse>
                      </soapenv:Body>
                    </soapenv:Envelope>
                    """)));

        ResultadoPadron resultado = adapter.consultar(new Ruc("20000000011"));

        // DEC-P06: "error o XML inesperado del padrón" -> 502; nunca OK con identidad mezclada.
        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.ERROR_PROVEEDOR);
        assertThat(resultado.contribuyente()).isNull();
    }

    @Test
    void R_06_senueloDdpNumrucEnHeaderClasificaErrorProveedor() {
        // R-1 caso A (atacante-producto, re-revisión): ddp_numruc SEÑUELO = solicitado dentro de
        // soapenv:Header + bloque de respuesta con ddp_numruc y datos de OTRO RUC. La extracción
        // global al documento tomaba la primera ocurrencia (el señuelo del Header), contrastaba
        // OK y componía identidad mezclada; la extracción acotada al bloque lee el RUC real.
        wireMock.stubFor(post(anyUrl())
            .withRequestBody(containing("getDatosPrincipales"))
            .withRequestBody(containing("20000000012"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "text/xml;charset=UTF-8")
                .withBody("""
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:serv="http://service.consultaruc.registro.servicio2.sunat.gob.pe">
                      <soapenv:Header>
                        <serv:ddp_numruc>20000000012</serv:ddp_numruc>
                      </soapenv:Header>
                      <soapenv:Body>
                        <serv:getDatosPrincipalesResponse>
                          <serv:ddp_numruc>20000000098</serv:ddp_numruc>
                          <serv:ddp_nombre>EMPRESA OTRO RUC HEADER SAC</serv:ddp_nombre>
                          <serv:desc_estado>ACTIVO</serv:desc_estado>
                          <serv:desc_flag22>HABIDO</serv:desc_flag22>
                          <serv:desc_tpoemp>PERSONA JURIDICA</serv:desc_tpoemp>
                          <serv:ddp_ubigeo>150101</serv:ddp_ubigeo>
                          <serv:desc_tipvia>AV.</serv:desc_tipvia>
                          <serv:ddp_nomvia>OTRO RUC 098</serv:ddp_nomvia>
                        </serv:getDatosPrincipalesResponse>
                      </soapenv:Body>
                    </soapenv:Envelope>
                    """)));

        ResultadoPadron resultado = adapter.consultar(new Ruc("20000000012"));

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.ERROR_PROVEEDOR);
        assertThat(resultado.contribuyente()).isNull();
    }

    @Test
    void R_06_ddpNumrucDuplicadoEnElBloqueClasificaErrorProveedor() {
        // R-1 caso B (atacante-producto): dentro del bloque, ddp_numruc DUPLICADO (1º = solicitado,
        // 2º = otro RUC) con los datos del otro. La extracción por primera ocurrencia contrastaba
        // el 1º y dava OK con identidad mezclada; la regla "cada campo exactamente una vez" lo
        // rechaza como ambiguo (DEC-P06: formato inesperado).
        wireMock.stubFor(post(anyUrl())
            .withRequestBody(containing("getDatosPrincipales"))
            .withRequestBody(containing("20000000013"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "text/xml;charset=UTF-8")
                .withBody("""
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:serv="http://service.consultaruc.registro.servicio2.sunat.gob.pe">
                      <soapenv:Body>
                        <serv:getDatosPrincipalesResponse>
                          <serv:ddp_numruc>20000000013</serv:ddp_numruc>
                          <serv:ddp_numruc>20000000097</serv:ddp_numruc>
                          <serv:ddp_nombre>EMPRESA OTRO RUC DUPLICADO SAC</serv:ddp_nombre>
                          <serv:desc_estado>ACTIVO</serv:desc_estado>
                          <serv:desc_flag22>HABIDO</serv:desc_flag22>
                          <serv:desc_tpoemp>PERSONA JURIDICA</serv:desc_tpoemp>
                          <serv:ddp_ubigeo>150101</serv:ddp_ubigeo>
                          <serv:desc_tipvia>AV.</serv:desc_tipvia>
                          <serv:ddp_nomvia>OTRO RUC 097</serv:ddp_nomvia>
                        </serv:getDatosPrincipalesResponse>
                      </soapenv:Body>
                    </soapenv:Envelope>
                    """)));

        ResultadoPadron resultado = adapter.consultar(new Ruc("20000000013"));

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.ERROR_PROVEEDOR);
        assertThat(resultado.contribuyente()).isNull();
    }

    @Test
    void R_06_dosBloquesGetDatosPrincipalesResponseClasificaErrorProveedor() {
        // R-1 regla (a): debe existir exactamente UN getDatosPrincipalesResponse en el documento.
        // Hoy el código tomaba item(0) y daba OK con los datos del primer bloque (RUC coincide).
        wireMock.stubFor(post(anyUrl())
            .withRequestBody(containing("getDatosPrincipales"))
            .withRequestBody(containing("20000000014"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "text/xml;charset=UTF-8")
                .withBody("""
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:serv="http://service.consultaruc.registro.servicio2.sunat.gob.pe">
                      <soapenv:Body>
                        <serv:getDatosPrincipalesResponse>
                          <serv:ddp_numruc>20000000014</serv:ddp_numruc>
                          <serv:ddp_nombre>EMPRESA PRIMER BLOQUE SAC</serv:ddp_nombre>
                          <serv:desc_estado>ACTIVO</serv:desc_estado>
                          <serv:desc_flag22>HABIDO</serv:desc_flag22>
                          <serv:desc_tpoemp>PERSONA JURIDICA</serv:desc_tpoemp>
                          <serv:ddp_ubigeo>150101</serv:ddp_ubigeo>
                          <serv:desc_tipvia>AV.</serv:desc_tipvia>
                          <serv:ddp_nomvia>PRIMER BLOQUE 014</serv:ddp_nomvia>
                        </serv:getDatosPrincipalesResponse>
                        <serv:getDatosPrincipalesResponse>
                          <serv:ddp_numruc>20000000096</serv:ddp_numruc>
                          <serv:ddp_nombre>EMPRESA SEGUNDO BLOQUE SAC</serv:ddp_nombre>
                          <serv:desc_estado>ACTIVO</serv:desc_estado>
                          <serv:desc_flag22>HABIDO</serv:desc_flag22>
                          <serv:desc_tpoemp>PERSONA JURIDICA</serv:desc_tpoemp>
                          <serv:ddp_ubigeo>150101</serv:ddp_ubigeo>
                          <serv:desc_tipvia>AV.</serv:desc_tipvia>
                          <serv:ddp_nomvia>SEGUNDO BLOQUE 096</serv:ddp_nomvia>
                        </serv:getDatosPrincipalesResponse>
                      </soapenv:Body>
                    </soapenv:Envelope>
                    """)));

        ResultadoPadron resultado = adapter.consultar(new Ruc("20000000014"));

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.ERROR_PROVEEDOR);
        assertThat(resultado.contribuyente()).isNull();
    }

    /** Escapa lo mínimo para interpolar un valor dentro de un literal XML entre comillas. */
    private static String escaparAtributoXml(String valor) {
        return valor.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;");
    }

    /** Cuántas peticiones llegaron al stub con este RUC en el cuerpo (request journal). */
    private static long peticionesAlStub(String ruc) {
        return wireMock.getAllServeEvents().stream()
            .filter(evento -> evento.getRequest().getBodyAsString().contains(ruc))
            .count();
    }

    /**
     * Localiza {@code infra/wiremock/} (con mappings/ y __files/) subiendo desde el directorio
     * de trabajo, para que el *IT funcione tanto desde backend/ como desde la raíz del repo.
     */
    private static Path localizarStubsVersionados() {
        Path dir = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        while (dir != null) {
            Path candidato = dir.resolve(Path.of("infra", "wiremock"));
            if (Files.isDirectory(candidato.resolve("mappings"))
                && Files.isDirectory(candidato.resolve("__files"))) {
                return candidato;
            }
            dir = dir.getParent();
        }
        throw new IllegalStateException(
            "No se encontró infra/wiremock (mappings + __files) desde " + System.getProperty("user.dir"));
    }
}
