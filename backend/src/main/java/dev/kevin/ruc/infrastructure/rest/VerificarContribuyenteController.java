package dev.kevin.ruc.infrastructure.rest;

import dev.kevin.ruc.application.port.in.VerificarContribuyenteUseCase;
import dev.kevin.ruc.domain.model.EstadoOperacion;
import dev.kevin.ruc.domain.model.ResultadoVerificacion;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adaptador de entrada CU-01 · {@code GET /api/v1/taxpayers/{ruc}} (plan §4-§5; R-01..R-07,
 * R-14..R-16, R-18, R-19). Rol CONSUMER exigido por {@link SecurityConfig}; {@code consultadoPor}
 * = claim {@code sub} del JWT autenticado. Mapea el {@link ResultadoVerificacion} a las
 * respuestas exactas de plan §5: 200 con 9 campos (OK), 404/502/504 con ProblemDetail que
 * incluye {@code estadoOperacion} (DEC-P06). El 400 (RUC inválido) y el 503 (dependencia no
 * disponible) los traduce {@link ProblemDetailAdvice}.
 */
@RestController
@RequestMapping("/api/v1/taxpayers")
@Tag(name = "taxpayers", description = "Verificación de terceros (CU-01, plan §5)")
public class VerificarContribuyenteController {

    private final VerificarContribuyenteUseCase useCase;

    public VerificarContribuyenteController(VerificarContribuyenteUseCase useCase) {
        this.useCase = useCase;
    }

    @GetMapping("/{ruc}")
    @Operation(summary = "Verifica un contribuyente por RUC (CU-01)")
    @ApiResponses({
        // El 200 declara su schema explícito: el método devuelve ResponseEntity<?> (200 con
        // VerificacionResponse o error con ProblemDetail) y springdoc no lo infiere solo (T-18/P-04).
        @ApiResponse(responseCode = "200", description = "OK: datos normalizados + origen + estadoOperacion",
            content = @Content(schema = @Schema(implementation = VerificacionResponse.class))),
        @ApiResponse(responseCode = "400", description = "RUC inválido (sin caché, padrón ni evento)",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "401", description = "No autenticado",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "403", description = "Autenticado sin rol CONSUMER",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "404", description = "NOT_FOUND",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "502", description = "ERROR_PROVEEDOR",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "504", description = "TIMEOUT",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "503", description = "Dependencia no disponible (sin estadoOperacion)",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<?> verificar(@PathVariable String ruc, @AuthenticationPrincipal Jwt jwt) {
        ResultadoVerificacion resultado = useCase.verificar(ruc, jwt.getSubject());
        if (resultado.estadoOperacion() == EstadoOperacion.OK) {
            return ResponseEntity.ok(VerificacionResponse.de(resultado));
        }
        return errorResponse(resultado.estadoOperacion());
    }

    /** Estados no-OK -> ProblemDetail con {@code estadoOperacion} (plan §5, DEC-P06). */
    private static ResponseEntity<ProblemDetail> errorResponse(EstadoOperacion estado) {
        return switch (estado) {
            case NOT_FOUND -> problem(HttpStatus.NOT_FOUND, "No taxpayer found for the given RUC", estado);
            case ERROR_PROVEEDOR -> problem(HttpStatus.BAD_GATEWAY, "The registry provider returned an error", estado);
            case TIMEOUT -> problem(HttpStatus.GATEWAY_TIMEOUT, "The registry provider timed out", estado);
            case OK -> throw new IllegalStateException("OK no se mapea a respuesta de error");
        };
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail, EstadoOperacion estado) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        // En este stack (Spring 7 + Jackson 3) las propiedades se serializan aplanadas en la
        // raíz del JSON: "estadoOperacion" queda como clave de primer nivel.
        problem.setProperty("estadoOperacion", estado.name());
        return ResponseEntity.status(status)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problem);
    }
}
