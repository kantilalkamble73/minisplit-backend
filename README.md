# MiniSplit — Backend

A Splitwise-style expense-splitting API built with **Spring Boot 3 (Java 17)**, **Spring Data JPA / Hibernate**, **PostgreSQL**, and **Spring Security + JWT**.

This repo contains the **backend only** (Controller → Service → Repository), per the assignment scope.

---

## 1. Tech Stack

| Layer | Choice |
|---|---|
| Language / Framework | Java 17, Spring Boot 3.2.5 |
| Persistence | Spring Data JPA / Hibernate, PostgreSQL |
| Auth | Spring Security + JWT (jjwt 0.11.5) |
| Build | Maven |
| Boilerplate | Lombok |

---

## 2. Project Structure

```
src/main/java/com/minisplit/
├── config/          # SecurityConfig (JWT filter chain, CORS, password encoder)
├── controller/       # REST controllers (Auth, Group, Expense, Balance, Settlement)
├── dto/               # Request/response DTOs (records of input validation + output shape)
├── entity/            # JPA entities (User, Group, Expense, ExpenseSplit, Settlement, SplitType)
├── exception/         # Custom exceptions + @RestControllerAdvice global handler
├── repository/        # Spring Data JPA repositories
├── security/          # JwtUtil, JwtAuthFilter, UserDetailsServiceImpl
└── service/           # Business logic (Auth, Group, Expense, Balance, Settlement, MoneyUtil)
```

---

## 3. Setup Instructions

### Prerequisites
- Java 17+
- Maven 3.8+
- PostgreSQL 14+ running locally (or via Docker)

### 3.1 Create the database
```sql
CREATE DATABASE minisplit;
```

### 3.2 Configure
Edit `src/main/resources/application.properties` (or override via environment variables):

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/minisplit
spring.datasource.username=postgres
spring.datasource.password=postgres

app.jwt.secret=${JWT_SECRET:...}
app.jwt.expiration-ms=${JWT_EXPIRATION_MS:86400000}
```

`spring.jpa.hibernate.ddl-auto=update` is used so tables are created automatically on first run — no manual migration needed for this assignment.

### 3.3 Run
```bash
mvn spring-boot:run
```
The API starts on `http://localhost:8080`.

### 3.4 Build a jar
```bash
mvn clean package
java -jar target/minisplit-backend-1.0.0.jar
```

---

## 4. API Overview

All endpoints except `/api/auth/**` require a `Authorization: Bearer <token>` header.

| Method | Endpoint | Notes |
|---|---|---|
| POST | `/api/auth/register` | `{ name, email, password }` → returns JWT |
| POST | `/api/auth/login` | `{ email, password }` → returns JWT |
| POST | `/api/groups` | `{ name, memberEmails: [...] }` — creator is auto-added |
| GET | `/api/groups` | Groups the current user belongs to |
| GET | `/api/groups/{id}` | Members + recent activity feed (expenses + settlements) |
| POST | `/api/groups/{id}/expenses` | Add an expense (see body shape below) |
| GET | `/api/groups/{id}/expenses?page=&size=` | Paginated expense list |
| GET | `/api/groups/{id}/balances` | Net balance per member |
| GET | `/api/groups/{id}/simplify` | Minimum settlement transaction plan |
| POST | `/api/groups/{id}/settlements` | Record a settle-up (cash/UPI outside the app) |
| GET | `/api/groups/{id}/settlements` | Settlement history |

### Add-expense request body
```json
{
  "description": "Dinner at Cafe X",
  "amount": 100.00,
  "paidById": "uuid-of-payer",
  "splitType": "EQUAL",   // EQUAL | PERCENTAGE | EXACT
  "splits": [
    { "userId": "uuid-1" },
    { "userId": "uuid-2" },
    { "userId": "uuid-3" }
  ]
}
```
For `PERCENTAGE`, each split entry also needs `"value": <percentage>` (must sum to 100).
For `EXACT`, each split entry needs `"value": <exact amount>` (must sum to the total).

Only the users listed in `splits` owe a share — the payer does **not** need to be included in their own split (e.g. treating a friend).

---

## 5. Core Logic & Assumptions

### 5.1 Split calculation (no money created or lost)
All money math is done in the **smallest currency unit** (paise/cents) as `long`s internally (`MoneyUtil`), never as floating point, to avoid rounding drift.

- **EQUAL**: `total_paise / n` is the base share; the remaining `total_paise % n` paise are distributed one-at-a-time to the first N members in the order they were submitted, so the shares always sum exactly to the total (e.g. ₹100 / 3 → ₹33.34 + ₹33.33 + ₹33.33).
- **PERCENTAGE**: percentages must sum to exactly 100 (±0.01 tolerance for floating input) or the request is rejected with `400 Bad Request`. Each share is computed as `total * pct / 100` (rounded half-up), and any leftover rounding paisa is folded into the last split so the sum is always exact.
- **EXACT**: entered amounts must sum to exactly the total amount (±0.01 tolerance) or the request is rejected. The same rounding-safety fold is applied.
- The computed `amountOwed` per split is **persisted** on `ExpenseSplit` at creation time and never recomputed later — so changing the splitting algorithm in the future won't silently alter historical expenses.

### 5.2 Net balances (`GET /balances`)
For every member of a group, across **all** expenses and settlements in that group:

```
netBalance(user) = Σ(expense.amount where user paid)
                  − Σ(expenseSplit.amountOwed where user owes)
                  + Σ(settlement.amount where user paid)
                  − Σ(settlement.amount where user received)
```

Positive = user is owed money overall. Negative = user owes money overall. This nets out every pairwise interaction into a single number per person, as required (someone might owe person A from one expense but be owed more by A overall from another).

### 5.3 Debt simplification (`GET /simplify`)
Greedy algorithm, following the assignment's hint exactly:
1. Compute net balances (as above), discard anyone at zero.
2. Repeatedly find whoever is owed the **most** (max creditor) and whoever owes the **most** (max debtor).
3. Settle `min(|creditor|, |debtor|)` between that pair, record it as one transaction.
4. Remove anyone who reaches zero; repeat until the list is empty.

This runs on integer paise values (not floating point), so there is never a stray ₹0.01 leftover transaction or an infinite loop from rounding drift. An already-settled group (all balances zero) returns an empty list, not an error.

### 5.4 Settle Up — overpayment policy (documented choice)
If someone records a settlement **larger** than what was actually owed between the two members, MiniSplit **allows it** rather than rejecting it. The extra amount simply flips/overshoots their net balance — exactly as a real accidental overpayment would. This keeps the settle-up action simple (it's just "I paid X to Y outside the app", full stop) and consistent: balances always reflect the true recorded history, and the next `/simplify` call will naturally show the correction the other way if the overpayment created a new debt.

### 5.5 Rounding tolerance
Percentage/exact-amount validation uses a `0.01` tolerance (`MoneyUtil.approximatelyEquals`) to absorb floating-point input noise from clients (e.g. `33.33 + 33.33 + 33.34` should not be rejected due to binary float artifacts), while still rejecting genuinely wrong totals.

---

## 6. Edge Cases Covered

- ✅ EQUAL split with a non-divisible amount — exact remainder distribution, no money created/lost.
- ✅ PERCENTAGE not summing to 100 → `400` with a clear message.
- ✅ EXACT not summing to the total → `400` with a clear message.
- ✅ All-zero-balance group → `/simplify` returns `[]`, not an error.
- ✅ Payer excluded from their own expense split (treating a friend) — fully supported; `splits` doesn't need to include `paidById`.
- ✅ Settling more than what's owed — allowed, flips the balance (see 5.4).
- ✅ 2-member group — simplify naturally collapses to a single transaction.
- ✅ Access control — every group-scoped endpoint verifies the authenticated user is actually a member of that group (`403` otherwise).

---

## 7. Data Model

See entities in `entity/` — matches the assignment's suggested schema (`User`, `Group` with a `group_members` join table, `Expense`, `ExpenseSplit`, `Settlement`), with UUID primary keys and `BigDecimal(19,2)` for all money columns.

---

## 8. What's Not Included

This deliverable is backend-only, per request — no frontend (React/Vite) is included here.
