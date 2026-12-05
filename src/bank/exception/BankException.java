package bank.exception;

/**
 * Parent of all banking errors.
 * Catching BankException catches every error our bank can throw
 * (INHERITANCE: the other exception classes "extend" this one).
 *
 * It extends Exception (not RuntimeException), so Java forces us to either
 * catch it or declare "throws BankException" - we cannot forget an error case.
 */
public class BankException extends Exception {

    // The message is what the client finally sees after the word "ERROR".
    public BankException(String message) {
        super(message); // pass the text to the Exception class, it stores it for getMessage()
    }
}
