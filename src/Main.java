import bank.database.Database;
import bank.exception.BankException;
import bank.model.AccountType;
import bank.service.Bank;
import bank.ui.ConsoleUI;

/** Starting point of the Online Banking Transaction Simulator. */
public class Main {

    public static void main(String[] args) throws BankException {
        // Connect to MySQL. If it fails, database is null and the bank works in memory only.
        Database database = Database.connect();

        // The bank loads its saved accounts and transactions from the database
        Bank bank = new Bank("Online Banking Transaction Simulator", database);

        // First run (nothing saved yet): create a few ready-made accounts
        if (bank.getAllAccounts().isEmpty()) {
            bank.openAccount(AccountType.SAVINGS, "Ahmed", "1111", 1000);   // ACC1001
            bank.openAccount(AccountType.CHECKING, "Sara", "2222", 500);    // ACC1002
            bank.openAccount(AccountType.SAVINGS, "Omar", "3333", 2000);    // ACC1003
            bank.openAccount(AccountType.CHECKING, "Lana", "4444", 750);    // ACC1004
        }

        new ConsoleUI(bank).start();

        if (database != null) {
            database.close();
        }
    }
}
