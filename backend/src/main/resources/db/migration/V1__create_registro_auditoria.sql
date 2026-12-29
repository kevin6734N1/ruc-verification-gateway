-- ADR-005 / plan §5: historial ENT-005.
CREATE TABLE registro_auditoria (
    event_id UUID PRIMARY KEY,
    ruc CHAR(11) NOT NULL CHECK (ruc ~ '^[0-9]{11}$'),
    consultado_por VARCHAR(128) NOT NULL,
    consultado_en TIMESTAMPTZ NOT NULL,
    estado_operacion VARCHAR(32) NOT NULL CHECK (
        estado_operacion IN ('OK', 'NOT_FOUND', 'ERROR_PROVEEDOR', 'TIMEOUT')
    ),
    origen VARCHAR(32) NULL CHECK (
        origen IS NULL OR origen IN ('HIT_CACHE', 'FETCHED_SOAP')
    ),
    latencia_ms BIGINT NOT NULL CHECK (latencia_ms >= 0),
    persistido_en TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_registro_auditoria_paginado
    ON registro_auditoria (persistido_en DESC, event_id DESC);

CREATE FUNCTION reject_registro_auditoria_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'registro_auditoria es inmutable (RN-12)';
END;
$$;

CREATE TRIGGER registro_auditoria_inmutable
BEFORE UPDATE OR DELETE ON registro_auditoria
FOR EACH ROW
EXECUTE FUNCTION reject_registro_auditoria_mutation();
