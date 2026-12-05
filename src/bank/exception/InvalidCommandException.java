package bank.exception;

/** Thrown when a line sent by a client is not a valid command. */
public class InvalidCommandException extends BankException {

    // Examples: unknown command, wrong number of arguments, text instead of a number.
    public InvalidCommandException(String message) {
        super(message);
    }
}
