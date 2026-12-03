package bank.exception;

/** Thrown when an account does not have enough money for a withdrawal or transfer. */
public class InsufficientFundsException extends BankException {

    public InsufficientFundsException() {
        super("Insufficient funds");
    }
}
