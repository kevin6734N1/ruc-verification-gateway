package dev.kevin.ruc.infrastructure.rest;

import dev.kevin.ruc.application.port.in.ConsultarMetricasUseCase;
import dev.kevin.ruc.domain.model.MetricasOperativas;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adaptador de entrada CU-04 · {@code GET /api/v1/stats} (plan §5; R-13, R-14). Rol ADMIN
 * exigido por {@link SecurityConfig}. Devuelve el record de dominio {@link MetricasOperativas}:
 * sus 4 componentes son exactamente el contrato DEC-P04 ({@code volumenTotal},
 * {@code distribucionPorEstado} con las 4 claves siempre, {@code tasaCacheHit},
 * {@code latenciaPromedioMs}). El 503 (PostgreSQL no disponible) lo traduce
 * {@link ProblemDetailAdvice}.
 */
@RestController
@RequestMapping("/api/v1/stats")
public class ConsultarMetricasController {

    private final ConsultarMetricasUseCase useCase;

    public ConsultarMetricasController(ConsultarMetricasUseCase useCase) {
        this.useCase = useCase;
    }

    @GetMapping
    @Operation(summary = "Consulta los indicadores operativos del historial (CU-04)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Métricas DEC-P04 sobre todo el histórico"),
        @ApiResponse(responseCode = "401", description = "No autenticado",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "403", description = "Autenticado sin rol ADMIN",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "503", description = "PostgreSQL no disponible",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public MetricasOperativas stats() {
        return useCase.consultar();
    }
}
