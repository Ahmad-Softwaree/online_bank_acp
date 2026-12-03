package bank.exception;

/** Thrown when an account id does not exist in the bank. */
public class AccountNotFoundException extends BankException {

    public AccountNotFoundException(int accountId) {
        super("Account not found: " + accountId);
    }
}
