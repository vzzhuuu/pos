# POS for a wholesale pharmacy

A point-of-sale and stock system built around how a wholesale pharmacy actually works: stock has expiry dates, prices differ by customer, goods are sold before the purchase is keyed in, and every correction has to leave a trail.

**Status: in active development, not deployed.** The backend, tests and most screens are done. User management and a first-run setup screen are next (see [Roadmap](#roadmap)).

![Sales History](docs/screenshots/sales-history.png)

## What it does

- **Selling:** multi-tab sales screen, retail and wholesale price tiers, line and overall discounts, units and cartons, paid or on-account sales (COD, weekly, monthly), receipts.
- **Stock by batch:** every purchase creates batches with expiry dates. Sales take the earliest-expiring batch first (FEFO) and cost comes from the batch actually sold. Expired stock can't be sold.
- **Purchasing:** purchase entry, history, and corrections (reverse a purchase, fix an expiry date, correct a buy price and restate the profit on units already sold).
- **Debts:** outstanding balances per customer and payments.
- **Reports:** sales by item, product or customer, profit by product, CSV export, dashboard, near-expiry and reorder alerts.
- **Admin:** roles and permissions, audit log, shop settings.
  | | |
  |---|---|
  | ![Stock and expiry](docs/screenshots/stock-expiry.png) | ![Missing purchases](docs/screenshots/missing-purchases.png) |
  | ![Purchase history](docs/screenshots/purchase-history.png) | ![Roles](docs/screenshots/roles.png) |

## Design decisions

- **Corrections are reversals, never edits.** A sale or purchase that was wrong is reversed or corrected with a reason. History isn't rewritten. Everything is written to an audit log.
- **Selling beyond stock needs approval.** Stock can't go negative unless someone with the permission (or a manager entering their PIN) confirms it with a reason. The sale's cost stays "pending" until the purchase is entered, and profit reports say so instead of guessing.
- **The server owns the numbers.** The browser never decides who made a sale, what the list price is, or what stock is. Those are worked out and checked on the server, and a price or discount change needs permission.
- **Permissions are enforced in the API.** Roles live in the database. A cashier's API responses don't contain buy prices, costs or profit, so hiding them in the UI isn't the only protection.
- **PIN approvals with lockout.** A manager can approve a single action from a cashier's session with their PIN. Wrong PINs lock the approver out for a few minutes.

## Tech Stack

Java 21, Spring Boot 3.4, PostgreSQL, Flyway migrations, Spring Security (session login), and a plain JavaScript single-page frontend served by the same app. About 290 automated tests (JUnit, MockMvc, Mockito) run against a real Postgres.

## Run it locally

You need Java 21 and PostgreSQL.

1. Create two databases: `pos` (the app) and `pos_test` (the tests).
2. Copy `src/main/resources/application-local.properties.example` to `application-local.properties` in the same folder and put your own database details in it. That file is git-ignored.
3. Start the app:
```
./mvnw spring-boot:run "-Dspring-boot.run.profiles=local,dev"
```

4. Open http://localhost:8080. On the first start the app creates sample data and prints the `admin` password once in the console. There are no default passwords.
   For a pharmacy-flavoured demo, with products, 30 days of sales, a reversed sale, a correction and a return, use a separate empty database and the `demo` profile:

```
./mvnw spring-boot:run "-Dspring-boot.run.profiles=local,demo" "-Dspring-boot.run.arguments=--spring.datasource.url=jdbc:postgresql://localhost:5432/pos_demo"
```

It prints logins for an admin, a manager (with an approval PIN) and a cashier. On Windows PowerShell, put each `-D...` argument in quotes.

Run the tests with `./mvnw test` (needs the `pos_test` database).

## Security notes

- Credentials are never committed. The database password lives in a git-ignored file.
- No default accounts: seeded passwords are random and shown once.
- Logins are throttled, sessions use `SameSite=Strict` and `HttpOnly` cookies, and idle sessions expire.
- Not yet done for production: HTTPS, CSRF tokens and a changed profile setup. Don't expose this to the internet as it stands.

## Roadmap

- User management and a first-run "create the admin" screen
- Protection against double-submitted sales and purchases
- Stock adjustment screen and stocktake
- Scheduled backups with a tested restore
- Supplier invoice numbers with duplicate detection

---
Shared as a portfolio project. You're welcome to read the code and run it locally. 
 