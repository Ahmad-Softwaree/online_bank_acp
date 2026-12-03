package bank.exception;

/** Thrown when a line sent by a client is not a valid command. */
public class InvalidCommandException extends BankException {

    public InvalidCommandException(String message) {
        super(message);
    }
}
