package de.enessosa.testing;

/** Fehler mit einer Meldung für den Nutzer, wird ohne Stacktrace ausgegeben. */
public class UserError extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UserError(String message) {
        super(message);
    }
}
