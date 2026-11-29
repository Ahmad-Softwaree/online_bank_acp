package bank.exception;

/** Thrown when an account does not have enough money for a withdrawal. */
public class InsufficientFundsException extends BankException {

    public InsufficientFundsException(String accountNumber) {
        super("Insufficient funds in " + accountNumber);
    }
}
