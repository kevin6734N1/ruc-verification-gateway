package dev.kevin.ruc.application.port.out;

import dev.kevin.ruc.domain.model.Ruc;

/**
 * Puerto del padrón externo (ADR-002, R-03, R-19). El adaptador SOAP de infrastructure
 * encapsula protocolo, XML, timeout total (SOAP_TIMEOUT_MS) y la clasificación
 * OK / NOT_FOUND / ERROR_PROVEEDOR / TIMEOUT; el dominio y este puerto no los conocen.
 */
public interface PadronPort {

    ResultadoPadron consultar(Ruc ruc);
}
