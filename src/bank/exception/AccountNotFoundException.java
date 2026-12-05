package bank.exception;

/** Thrown when an account (by id or by username) does not exist. */
public class AccountNotFoundException extends BankException {

    // Used when we look an account up by its numeric id.
    public AccountNotFoundException(int accountId) {
        super("Account not found: " + accountId);
    }

    // Used when we look an account up by username (for example in TRANSFER).
    // Two constructors with different parameters = constructor OVERLOADING.
    public AccountNotFoundException(String username) {
        super("No user named '" + username + "'");
    }
}
