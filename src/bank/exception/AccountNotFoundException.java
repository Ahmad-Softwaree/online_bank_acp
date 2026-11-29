package bank.exception;

/** Thrown when an account number does not exist in the bank. */
public class AccountNotFoundException extends BankException {

    public AccountNotFoundException(String accountNumber) {
        super("Account not found: " + accountNumber);
    }
}
