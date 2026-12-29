package dev.kevin.ruc.application.port.in;

import dev.kevin.ruc.domain.model.ResultadoVerificacion;

/** Puerto de entrada CU-01 · Verificar contribuyente (lo consumen los controladores REST). */
public interface VerificarContribuyenteUseCase {

    /**
     * @param ruc            RUC solicitado; se valida antes de tocar caché, padrón o broker (R-01, RN-02).
     * @param consultadoPor  claim {@code sub} del JWT autenticado; lo resuelve el borde de infrastructure.
     */
    ResultadoVerificacion verificar(String ruc, String consultadoPor);
}
