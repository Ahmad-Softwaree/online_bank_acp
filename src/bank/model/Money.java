package bank.model;

import java.util.Locale;

/** Small helper for showing money the same way everywhere. */
public final class Money {

    private Money() {
        // no objects needed, only static methods
    }

    public static String format(double amount) {
        return String.format(Locale.US, "$%,.2f", amount);
    }
}
