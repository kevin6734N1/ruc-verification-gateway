package dev.kevin.ruc.application.port.out;

/** Fallo técnico de una dependencia; no contiene transporte HTTP ni detalles de infraestructura. */
public class DependencyUnavailableException extends RuntimeException {

    public DependencyUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public DependencyUnavailableException(Throwable cause) {
        super(cause);
    }
}
