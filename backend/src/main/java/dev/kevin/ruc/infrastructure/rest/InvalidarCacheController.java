package dev.kevin.ruc.infrastructure.rest;

import dev.kevin.ruc.application.port.in.InvalidarCacheUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adaptador de entrada CU-02 · {@code DELETE /api/v1/taxpayers/{ruc}/cache} (plan §5;
 * R-01, R-11, R-14). Rol ADMIN exigido por {@link SecurityConfig} ANTES de validar el
 * formato del RUC (INV-07). Respuesta 204 idempotente exista o no la clave (DEC-P03);
 * el 400 (RUC inválido) y el 503 (Redis no disponible, sin fingir 204) los traduce
 * {@link ProblemDetailAdvice}.
 */
@RestController
@RequestMapping("/api/v1/taxpayers")
public class InvalidarCacheController {

    private final InvalidarCacheUseCase useCase;

    public InvalidarCacheController(InvalidarCacheUseCase useCase) {
        this.useCase = useCase;
    }

    @DeleteMapping("/{ruc}/cache")
    @Operation(summary = "Invalida la entrada de caché de un RUC (CU-02)")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Entrada invalidada o ya ausente (idempotente)"),
        @ApiResponse(responseCode = "400", description = "RUC inválido (sin tocar Redis)",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "401", description = "No autenticado",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "403", description = "Autenticado sin rol ADMIN",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "503", description = "Redis no disponible (no finge 204)",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> invalidar(@PathVariable String ruc) {
        useCase.invalidar(ruc);
        return ResponseEntity.noContent().build();
    }
}
