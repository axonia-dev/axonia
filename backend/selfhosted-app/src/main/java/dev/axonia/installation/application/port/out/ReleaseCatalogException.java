package dev.axonia.installation.application.port.out;

/** The catalog gave no list: it could not be reached in time, or it answered with something other than one. */
public class ReleaseCatalogException extends Exception {

    private static final long serialVersionUID = 1L;

    public enum Kind {
        UNREACHABLE, REFUSED
    }

    private final Kind kind;

    public ReleaseCatalogException(Kind kind, Throwable cause) {

        super(kind.name(), cause);
        this.kind = kind;
    }

    public Kind kind() {

        return kind;
    }
}
