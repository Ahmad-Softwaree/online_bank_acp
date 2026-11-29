# Online Banking Transaction Simulator

Final project for **Advanced Computer Programming (ACP)**.
A terminal (no GUI) Java program that simulates an online bank: customers open
accounts, log in, deposit, withdraw and transfer money, and a simulation runs
many customers **at the same time** on different threads to show that the bank
stays correct.

## How to run

Requires Java 17 or newer and MySQL (running on this computer).

1. Open `db.properties` and write your MySQL password after `db.password=`.
2. Double-click `run.bat`.

**By hand**, from this folder:

```
javac -d out src\Main.java src\bank\model\*.java src\bank\exception\*.java src\bank\database\*.java src\bank\service\*.java src\bank\ui\*.java
java -cp "out;lib\*" Main
```

The program creates the `online_bank` database and its tables by itself.
If MySQL cannot be reached (wrong password, server stopped), it prints the
reason and still runs, but keeps the data in memory only.

### Ready-made accounts

| Account | Type     | Owner | PIN  | Balance |
|---------|----------|-------|------|---------|
| ACC1001 | Savings  | Ahmed | 1111 | $1,000  |
| ACC1002 | Checking | Sara  | 2222 | $500    |
| ACC1003 | Savings  | Omar  | 3333 | $2,000  |
| ACC1004 | Checking | Lana  | 4444 | $750    |

These are created the first time the program runs (when the database is empty).

## Database (JDBC)

Accounts and transactions are saved in MySQL, so they are still there the next
time the program starts. All JDBC code is in `src/bank/database/Database.java`.

| Table | Columns |
|-------|---------|
| `accounts` | account_number (PK), type, owner_name, pin, balance |
| `transactions` | id (PK), type, from_account, to_account, amount, status, note, created_at |

| Operation | SQL | Method |
|-----------|-----|--------|
| Create | `INSERT` | `saveAccount()`, `saveTransaction()` |
| Read | `SELECT` | `loadAccounts()`, `loadTransactions()` |
| Update | `UPDATE` | `saveBalance()` |

To start again with a fresh bank, run `DROP DATABASE online_bank;` in MySQL.

## What the program does

**Main menu**

1. Open a new account (Savings or Checking)
2. Log in with account number + PIN → balance, deposit, withdraw, transfer, my transactions
3. Run transaction simulation – N customers (threads) do random transactions at the same time
4. Show all accounts
5. Show all transactions
6. Run month-end – savings accounts get 2% interest, checking accounts pay a $5 fee

**Account rules**

- **Savings**: balance can never go below zero; earns interest.
- **Checking**: can go down to -$500 (overdraft); pays a monthly fee.

**The simulation** prints every transaction with the customer (thread) that made
it, then compares the bank's total money with the expected total. If they match
("Money is consistent: YES"), no update was lost even though many threads changed
the same accounts together.

## Project structure

```
Online Banking Transaction Simulator/
├── run.bat                     compile + run
├── db.properties               MySQL url, user and password
├── README.md
├── lib/
│   └── mysql-connector-j-9.7.0.jar    MySQL JDBC driver
└── src/
    ├── Main.java               starting point: creates the bank and the menu
    └── bank/
        ├── model/              the data
        │   ├── Account.java            abstract base account (balance, lock)
        │   ├── SavingsAccount.java     interest, no overdraft
        │   ├── CheckingAccount.java    overdraft limit, monthly fee
        │   ├── Transaction.java        one record of history
        │   ├── AccountType.java        enum: SAVINGS, CHECKING
        │   ├── TransactionType.java    enum: DEPOSIT, WITHDRAW, TRANSFER, ...
        │   ├── TransactionStatus.java  enum: SUCCESS, FAILED
        │   ├── Identifiable.java       interface: "has an id"
        │   └── Money.java              formats amounts as $1,234.50
        ├── exception/          the errors
        │   ├── BankException.java              parent of all bank errors
        │   ├── AccountNotFoundException.java
        │   ├── InsufficientFundsException.java
        │   └── InvalidAmountException.java
        ├── database/           the storage
        │   └── Database.java               all JDBC code (MySQL)
        ├── service/            the logic
        │   ├── Bank.java                   accounts + deposit/withdraw/transfer
        │   ├── Repository.java             generic store Repository<T>
        │   └── TransactionSimulator.java   the multithreaded simulation
        └── ui/
            └── ConsoleUI.java          menus and keyboard input
```

## Where each lecture topic is used

| Lecture | Topic | Where in the code |
|---------|-------|-------------------|
| 01 | Classes, objects, constructors | every class |
| 01 | Encapsulation (private + getters) | `Account` – balance changes only through `deposit()` / `withdraw()` |
| 01 | Abstraction (abstract class) | `Account` |
| 01 | Inheritance, `super` | `SavingsAccount`, `CheckingAccount`, the exception classes |
| 01 | Polymorphism, `@Override` | `canWithdraw()`, `monthlyChange()`, `getType()` – used in `Bank.runMonthEnd()` |
| 01 | Interface | `Identifiable`, `Runnable` |
| 01 | `static`, `final` | account number counter, constants like `INTEREST_RATE` |
| 01 | Packages | `bank.model`, `bank.service`, `bank.exception`, `bank.ui` |
| 02 | Generics | `Repository<T extends Identifiable>`, `List<Transaction>` |
| 02 | Enums | `AccountType`, `TransactionType`, `TransactionStatus` |
| 03 | Inner class | `CustomerTask` inside `TransactionSimulator` |
| 03 | Varargs | `ConsoleUI.printMenu(String title, String... options)` |
| 03 | Annotations | `@Override` |
| 04 | Threads / `Runnable` | each simulated customer is a `Runnable` task |
| 04 | `synchronized` | `Repository` methods, account number generator |
| 04 | `ReentrantLock` | every `Account` has its own lock |
| 04 | Deadlock prevention | `Bank.transfer()` always locks the smaller account number first |
| 05 | Executor framework (thread pool) | `TransactionSimulator.run()` |
| 05 | Atomic variables | success / failed counters, transaction ids |
| 05 | Race condition prevention | the "Money is consistent" check at the end of the simulation |

| 06 | JDBC driver, `DriverManager`, `Connection` | `Database.connect()` |
| 06 | `Statement`, `ResultSet` | `createTables()`, `loadAccounts()`, `loadTransactions()` |
| 06 | `PreparedStatement` (INSERT / UPDATE) | `saveAccount()`, `saveBalance()`, `saveTransaction()` |
| 06 | `SQLException`, try-with-resources | every method of `Database` |

Lecture 07 (Networking) is not used, to keep the project simple.
