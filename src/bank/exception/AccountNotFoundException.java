package bank.exception;

/** Thrown when an account (by id or by username) does not exist. */
public class AccountNotFoundException extends BankException {

    public AccountNotFoundException(int accountId) {
        super("Account not found: " + accountId);
    }

    public AccountNotFoundException(String username) {
        super("No user named '" + username + "'");
    }
}
