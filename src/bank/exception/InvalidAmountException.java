package bank.exception;

/** Thrown when an amount is zero, negative or too large. */
public class InvalidAmountException extends BankException {

    // The Bank passes the exact reason ("must be greater than zero" or "too large").
    public InvalidAmountException(String message) {
        super(message);
    }
}
