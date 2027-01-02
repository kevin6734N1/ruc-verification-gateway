package dev.kevin.ruc.application.service;

import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.application.port.out.DependencyUnavailableException;
import dev.kevin.ruc.domain.model.MetricasOperativas;
import dev.kevin.ruc.domain.model.PaginaAuditorias;
import dev.kevin.ruc.domain.model.RegistroAuditoria;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T-16 · CU-03 con doble en memoria (sin Spring). Cubre la lógica del caso de uso:
 * validación de paginación ANTES de tocar el repositorio (DEC-P05), delegación con los
 * parámetros exactos y propagación del fallo de PostgreSQL sin fail-open.
 */
@Tag("CU-03")
class ConsultarAuditoriasServiceTest {

    private final AuditRepositoryFalso repo = new AuditRepositoryFalso();

    // 1 · Parámetros válidos → delega en el puerto con page/size exactos y devuelve su resultado.
    @Test
    void R_12_paginaValidaDelegaEnElPuertoYDevuelveSuResultado() {
        PaginaAuditorias esperada = new PaginaAuditorias(List.of(), 1, 10, 35);
        repo.respuesta = esperada;
        ConsultarAuditoriasService service = new ConsultarAuditoriasService(repo);

        PaginaAuditorias pagina = service.consultar(1, 10);

        assertThat(repo.llamadas).isEqualTo(1);
        assertThat(repo.ultimaPage).isEqualTo(1);
        assertThat(repo.ultimaSize).isEqualTo(10);
        assertThat(pagina).isSameAs(esperada);
    }

    // 2 · Fronteras de DEC-P05: page=0 y size=1/size=100 son VÁLIDOS (no se rechazan).
    @Test
    void R_12_fronterasValidasPage0Size1YSize100() {
        ConsultarAuditoriasService service = new ConsultarAuditoriasService(repo);

        service.consultar(0, 1);
        service.consultar(0, 100);

        assertThat(repo.llamadas).isEqualTo(2);
    }

    // 3 · Fuera de rango → PaginacionInvalidaException SIN tocar el repositorio.
    @Test
    void R_12_parametrosInvalidosSeRechazanSinTocarElRepositorio() {
        ConsultarAuditoriasService service = new ConsultarAuditoriasService(repo);

        assertThatThrownBy(() -> service.consultar(-1, 20))
            .isInstanceOf(PaginacionInvalidaException.class);
        assertThatThrownBy(() -> service.consultar(0, 0))
            .isInstanceOf(PaginacionInvalidaException.class);
        assertThatThrownBy(() -> service.consultar(0, -5))
            .isInstanceOf(PaginacionInvalidaException.class);
        assertThatThrownBy(() -> service.consultar(0, 101))
            .isInstanceOf(PaginacionInvalidaException.class);

        assertThat(repo.llamadas).isZero();
    }

    // 4 · PostgreSQL caído → propaga DependencyUnavailableException tal cual (→ 503, ADR-005).
    @Test
    void R_12_falloDePostgresPropagaSinFailOpen() {
        repo.caido = true;
        ConsultarAuditoriasService service = new ConsultarAuditoriasService(repo);

        assertThatThrownBy(() -> service.consultar(0, 20))
            .isInstanceOf(DependencyUnavailableException.class)
            .isSameAs(repo.fallo);
    }

    /** Doble en memoria de AuditRepositoryPort para CU-03 (save no lo usa este caso de uso). */
    private static final class AuditRepositoryFalso implements AuditRepositoryPort {
        int llamadas;
        int ultimaPage;
        int ultimaSize;
        PaginaAuditorias respuesta = new PaginaAuditorias(List.of(), 0, 20, 0);
        boolean caido;
        final DependencyUnavailableException fallo =
            new DependencyUnavailableException(new IllegalStateException("fake: PostgreSQL no disponible"));

        @Override
        public void save(RegistroAuditoria registro) {
            // CU-03 no escribe.
        }

        @Override
        public PaginaAuditorias findPage(int page, int size) {
            llamadas++;
            ultimaPage = page;
            ultimaSize = size;
            if (caido) {
                throw fallo;
            }
            return respuesta;
        }

        @Override
        public MetricasOperativas aggregateStats() {
            throw new UnsupportedOperationException("CU-03 no agrega métricas");
        }
    }
}
