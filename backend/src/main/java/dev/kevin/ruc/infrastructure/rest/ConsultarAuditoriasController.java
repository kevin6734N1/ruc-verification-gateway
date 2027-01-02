package dev.kevin.ruc.infrastructure.rest;

import dev.kevin.ruc.application.port.in.ConsultarAuditoriasUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adaptador de entrada CU-03 · {@code GET /api/v1/audits} (plan §5; R-10, R-12, R-14). Rol
 * ADMIN exigido por {@link SecurityConfig}. Paginación DEC-P05: {@code page=0&size=20} por
 * defecto, {@code size} máx. 100; sin filtros ni ordenaciones adicionales (el orden lo fija
 * ADR-005). El 400 (parámetros inválidos o de tipo incorrecto) y el 503 (PostgreSQL no
 * disponible) los traduce {@link ProblemDetailAdvice}.
 */
@RestController
@RequestMapping("/api/v1/audits")
public class ConsultarAuditoriasController {

    private final ConsultarAuditoriasUseCase useCase;

    public ConsultarAuditoriasController(ConsultarAuditoriasUseCase useCase) {
        this.useCase = useCase;
    }

    @GetMapping
    @Operation(summary = "Consulta el historial paginado de auditorías (CU-03)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página del historial (envoltorio DEC-P05)"),
        @ApiResponse(responseCode = "400", description = "Parámetros de paginación inválidos",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "401", description = "No autenticado",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "403", description = "Autenticado sin rol ADMIN",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "503", description = "PostgreSQL no disponible",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public AuditoriasPageResponse auditorias(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size) {
        return AuditoriasPageResponse.de(useCase.consultar(page, size));
    }
}
