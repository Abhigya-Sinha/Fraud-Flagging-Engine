# Double-Entry Ledger & Fraud-Flagging Engine

Final-year B.Tech CSE project built with **Java 17**, **Spring Boot**, **Spring JDBC**, and **PostgreSQL**.

## Key Features
- **Double-Entry Accounting:** Every transfer creates balanced `DEBIT` and `CREDIT` rows inside `journal_entries` tied to `journal_transactions`.
- **Deadlock-Safe Row Locking:** Locks accounts in deterministic order using `SELECT ... FOR UPDATE` inside `@Transactional` boundaries.
- **Automated Fraud Detection:** Flags high-value transfers and rapid debit bursts into `fraud_alerts`.

## Quick Start
1. Create database `ledger_db` in PostgreSQL and update `src/main/resources/application.yml`.
2. Run `mvn spring-boot:run`.
3. Test endpoints:
   - `POST /api/accounts`
   - `GET /api/accounts`
   - `POST /api/transfers`
   - `GET /api/fraud-alerts`
