package bank.exception;

/** Thrown when an amount is zero, negative or too large. */
public class InvalidAmountException extends BankException {

    public InvalidAmountException(String message) {
        super(message);
    }
}
