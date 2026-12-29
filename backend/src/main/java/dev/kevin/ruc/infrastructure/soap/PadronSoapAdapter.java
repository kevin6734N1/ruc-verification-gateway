package dev.kevin.ruc.infrastructure.soap;

import dev.kevin.ruc.application.port.out.PadronPort;
import dev.kevin.ruc.application.port.out.ResultadoPadron;
import dev.kevin.ruc.domain.model.Contribuyente;
import dev.kevin.ruc.domain.model.EstadoOperacion;
import dev.kevin.ruc.domain.model.Ruc;
import org.apache.camel.Exchange;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.builder.RouteBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Adaptador SOAP del padrón (ADR-002, T-07; INV-08, R-19). Implementa {@link PadronPort} y
 * es a la vez el {@link RouteBuilder} Camel de la ruta {@code direct:consultarPadron}: Camel
 * encapsula la ruta, el envelope SOAP, la transformación y la clasificación
 * OK / NOT_FOUND / ERROR_PROVEEDOR / TIMEOUT. El HTTP al padrón se hace con el
 * {@code java.net.http.HttpClient} del JDK dentro de la ruta (sin componente HTTP de Camel) y
 * el parseo XML deshabilita DTD y entidades externas (anti-XXE, disallow-doctype-decl).
 */
public class PadronSoapAdapter extends RouteBuilder implements PadronPort {

    private static final String ENDPOINT = "direct:consultarPadron";
    private static final String NAMESPACE = "http://service.consultaruc.registro.servicio2.sunat.gob.pe";
    private static final String SOAP_ENVELOPE_NS = "http://schemas.xmlsoap.org/soap/envelope/";
    /** Cabecera Camel por la que viaja el RUC solicitado para el contraste H-1. */
    private static final String HEADER_RUC_SOLICITADO = "rucSolicitado";

    private final String baseUrl;
    private final Duration timeout;
    private final HttpClient httpClient;
    private ProducerTemplate template;

    /**
     * @param baseUrl URL base del padrón simulado ( {@code app.soap.base-url} ).
     * @param timeout presupuesto total de la invocación, conexión y lectura incluidas
     *                ( {@code app.soap.timeout-ms}, SOAP_TIMEOUT_MS=3000 por defecto).
     */
    public PadronSoapAdapter(String baseUrl, Duration timeout) {
        this.baseUrl = baseUrl;
        this.timeout = timeout;
        this.httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    @Override
    public void configure() {
        // H-1 (ETAPA=A): consultar() delega en esta ruta vía ProducerTemplate; la ruta hace
        // HTTP + parse + clasificación. El template se crea aquí (arranque single-threaded).
        template = getContext().createProducerTemplate();
        // Una sola tentativa: sin redelivery ni reintentos Camel (ADR-002).
        from(ENDPOINT)
            .errorHandler(noErrorHandler())
            .process(this::consultarYParsear);
    }

    @Override
    public ResultadoPadron consultar(Ruc ruc) {
        // H-1 (atacante-producto): el RUC solicitado viaja por la ruta en la cabecera
        // "rucSolicitado" para contrastarlo con el ddp_numruc de la respuesta.
        return template.requestBodyAndHeader(ENDPOINT, envelope(ruc), HEADER_RUC_SOLICITADO,
            ruc.value(), ResultadoPadron.class);
    }

    /** Envelope SOAP getDatosPrincipales (ADR-002): namespace + RUC como parámetro. */
    private static String envelope(Ruc ruc) {
        return """
            <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:serv="%s">
              <soapenv:Body>
                <serv:getDatosPrincipales>
                  <serv:ddp_numruc>%s</serv:ddp_numruc>
                </serv:getDatosPrincipales>
              </soapenv:Body>
            </soapenv:Envelope>
            """.formatted(NAMESPACE, ruc.value());
    }

    /** Proceso de la ruta: HTTP al padrón + parse seguro + clasificación (ADR-002). */
    private void consultarYParsear(Exchange exchange) {
        String envelope = exchange.getIn().getBody(String.class);
        String rucSolicitado = exchange.getIn().getHeader(HEADER_RUC_SOLICITADO, String.class);
        if (rucSolicitado == null) {
            // Llamadas directas a la ruta sin cabecera (p. ej. ProducerTemplate): el RUC
            // solicitado viaja en el propio envelope del request (ddp_numruc).
            rucSolicitado = extraerRucDelEnvelope(envelope);
        }
        if (rucSolicitado == null) {
            // Fail-closed (H-1): sin RUC solicitado determinable no hay contraste posible.
            exchange.getMessage().setBody(new ResultadoPadron(EstadoOperacion.ERROR_PROVEEDOR, null));
            return;
        }
        exchange.getMessage().setBody(ejecutar(envelope, rucSolicitado));
    }

    /** Extrae el RUC solicitado del envelope del request (ddp_numruc); null si no es determinable. */
    private static String extraerRucDelEnvelope(String envelope) {
        try {
            return texto(parsearSeguro(envelope), "ddp_numruc");
        } catch (Exception e) {
            return null;
        }
    }

    private ResultadoPadron ejecutar(String envelope, String rucSolicitado) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(urlBase()))
            .header("Content-Type", "text/xml;charset=UTF-8")
            .POST(HttpRequest.BodyPublishers.ofString(envelope))
            .build();
        CompletableFuture<HttpResponse<String>> future =
            httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        HttpResponse<String> response;
        try {
            // H-2 (atacante-producto, bloqueante): deadline ÚNICO absoluto para toda la
            // invocación. orTimeout cota conexión + lectura por construcción (ADR-002 /
            // DEC-P05 / RNF-02: presupuesto total <= timeout); se eliminan los deadlines
            // independientes (connectTimeout + request.timeout) que sumaban ~2x en el peor caso.
            response = future.orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS).join();
        } catch (CompletionException e) {
            // B-1/B-2 (atacante-producto): orTimeout ya cota la espera del llamante — join()
            // devuelve como máximo en el deadline, también en apagado (aceptado en laboratorio).
            // Este cancel es best-effort y puede ser no-op: el exchange HTTP subyacente puede
            // seguir vivo hasta que el servidor responda (vinculado al límite H-4 declarado).
            future.cancel(true);
            Throwable causa = e.getCause();
            if (causa instanceof TimeoutException || causa instanceof HttpTimeoutException) {
                return new ResultadoPadron(EstadoOperacion.TIMEOUT, null);
            }
            if (causa instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            // IOException u otro fallo de transporte: ERROR_PROVEEDOR (DEC-P06).
            return new ResultadoPadron(EstadoOperacion.ERROR_PROVEEDOR, null);
        }
        if (response.statusCode() != 200) {
            // HTTP 5xx / SOAP Fault del proveedor (DEC-P06): nunca se cachea (RN-06).
            return new ResultadoPadron(EstadoOperacion.ERROR_PROVEEDOR, null);
        }
        return clasificarXml(response.body(), rucSolicitado);
    }

    private ResultadoPadron clasificarXml(String xml, String rucSolicitado) {
        Document doc;
        try {
            doc = parsearSeguro(xml);
        } catch (Exception e) {
            // XML roto o DOCTYPE/entidades externas (anti-XXE): ERROR_PROVEEDOR, nunca OK
            // con datos filtrados ni con contenido de entidades resueltas.
            return new ResultadoPadron(EstadoOperacion.ERROR_PROVEEDOR, null);
        }
        if (doc.getElementsByTagNameNS(SOAP_ENVELOPE_NS, "Fault").getLength() > 0) {
            return new ResultadoPadron(EstadoOperacion.ERROR_PROVEEDOR, null);
        }
        NodeList responses = doc.getElementsByTagNameNS(NAMESPACE, "getDatosPrincipalesResponse");
        // R-1 regla (a) (atacante-producto): exactamente UN bloque de respuesta en todo el
        // documento; 0 (XML que no es respuesta del padrón) o varios (ambigüedad) ->
        // ERROR_PROVEEDOR (DEC-P06: formato inesperado).
        if (responses.getLength() != 1) {
            return new ResultadoPadron(EstadoOperacion.ERROR_PROVEEDOR, null);
        }
        Element response = (Element) responses.item(0);
        if (!tieneAlgunCampo(response)) {
            // Respuesta vacía, sin ningún campo ddp_*/desc_* (DEC-P03): RUC inexistente.
            return new ResultadoPadron(EstadoOperacion.NOT_FOUND, null);
        }
        // R-1: los 8 campos se extraen ÚNICAMENTE de este bloque (nunca del documento completo
        // ni de soapenv:Header) y cada uno debe aparecer exactamente UNA vez dentro de él:
        // textoUnico devuelve null si el campo falta o está duplicado (-> ERROR_PROVEEDOR abajo).
        String ruc = textoUnico(response, "ddp_numruc");
        String razonSocial = textoUnico(response, "ddp_nombre");
        String estado = textoUnico(response, "desc_estado");
        String condicion = textoUnico(response, "desc_flag22");
        String tipo = textoUnico(response, "desc_tpoemp");
        String ubigeo = textoUnico(response, "ddp_ubigeo");
        String tipvia = textoUnico(response, "desc_tipvia");
        String nomvia = textoUnico(response, "ddp_nomvia");
        if (esVacio(ruc) || esVacio(razonSocial) || esVacio(estado) || esVacio(condicion)
            || esVacio(tipo) || esVacio(ubigeo) || esVacio(tipvia) || esVacio(nomvia)) {
            // Campo obligatorio ausente O duplicado (textoUnico devuelve null en ambos casos):
            // datos parciales o ambiguos -> ERROR_PROVEEDOR (ADR-002, R-1).
            return new ResultadoPadron(EstadoOperacion.ERROR_PROVEEDOR, null);
        }
        if (!rucSolicitado.equals(ruc)) {
            // H-1 (atacante-producto, bloqueante): el padrón respondió con un ddp_numruc
            // DISTINTO al solicitado (espejo roto, caché intermedia o XML trocado) -> identidad
            // mezclada: ERROR_PROVEEDOR (DEC-P06) y nunca OK, para no devolver datos de otro
            // RUC ni envenenar la caché bajo la clave equivocada (INV-02, DEC-P01).
            return new ResultadoPadron(EstadoOperacion.ERROR_PROVEEDOR, null);
        }
        // DEC-P01: desc_tipvia + " " + ddp_nomvia -> direccionFiscal; ddp_* extra se ignoran.
        return new ResultadoPadron(EstadoOperacion.OK, new Contribuyente(
            ruc, razonSocial, estado, condicion, tipo, ubigeo, tipvia + " " + nomvia));
    }

    /** Anti-XXE (ADR-002): DTDs y entidades externas deshabilitadas (disallow-doctype-decl). */
    private static Document parsearSeguro(String xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setExpandEntityReferences(false);
        return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    }

    private static boolean tieneAlgunCampo(Element response) {
        for (Node child = response.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNodeType() == Node.ELEMENT_NODE) {
                return true;
            }
        }
        return false;
    }

    private static String texto(Document doc, String localName) {
        NodeList nodes = doc.getElementsByTagNameNS(NAMESPACE, localName);
        if (nodes.getLength() == 0) {
            return null;
        }
        String value = nodes.item(0).getTextContent();
        return value == null ? null : value.trim();
    }

    /**
     * R-1 (atacante-producto): texto de un campo DENTRO del bloque de respuesta, exigiendo
     * exactamente una ocurrencia en él. Devuelve null si el campo falta o aparece más de una
     * vez (ambigüedad -> ERROR_PROVEEDOR aguas arriba): un señuelo en soapenv:Header o un
     * duplicado dentro del bloque nunca satisfacen el contraste ni componen la identidad.
     */
    private static String textoUnico(Element bloque, String localName) {
        NodeList nodes = bloque.getElementsByTagNameNS(NAMESPACE, localName);
        if (nodes.getLength() != 1) {
            return null;
        }
        String value = nodes.item(0).getTextContent();
        return value == null ? null : value.trim();
    }

    private static boolean esVacio(String value) {
        return value == null || value.isEmpty();
    }

    private String urlBase() {
        return baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
    }
}
