package bank.exception;

/** Thrown when an amount is zero or negative. */
public class InvalidAmountException extends BankException {

    public InvalidAmountException() {
        super("Amount must be greater than zero");
    }
}
