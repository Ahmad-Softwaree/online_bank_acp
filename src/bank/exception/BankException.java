package bank.exception;

/**
 * Parent of all banking errors.
 * Catching BankException catches every error our bank can throw.
 */
public class BankException extends Exception {

    public BankException(String message) {
        super(message);
    }
}
