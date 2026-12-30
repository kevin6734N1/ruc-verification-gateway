package dev.kevin.ruc.application.port.out;

import dev.kevin.ruc.domain.model.RegistroAuditoria;

public interface AuditRepositoryPort {

    void save(RegistroAuditoria registro);
}
