package de.enessosa.testing;

/** Error with a message for the user, printed without a stack trace. */
public class UserError extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UserError(String message) {
        super(message);
    }
}
