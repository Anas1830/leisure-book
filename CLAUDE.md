# CLAUDE.md: LeisureBook project memory

> **Claude:** read this file at the start of every session. It holds the rules of the project and how I want to work.
> You may update only **§11 Progress**, **§12 Decisions & notes** and **§13 Topics**, and only at the end of a part or step, or when I ask. Tell me when you change them.

---

## 1. The project

**LeisureBook** is a REST backend (no frontend) for booking **time slots** at a leisure centre, for example a trampoline park, an escape room or a cooking class. It is my **personal portfolio project**. It focuses on the correctness problems every booking or payment system has: **overbooking, the order lifecycle, safe retries and trusted payment results.**

**Main flow:**

1. A customer views activities and their time slots.
2. The customer creates an **order** for 1–5 slots. The spots are **held at once**, and the customer has **15 minutes to pay**.
3. The customer starts a payment on a **fake payment gateway** that lives inside the app.
4. The gateway calls our **signed webhook**, and the order becomes `PAID`.
5. If nobody pays in time, a **scheduled job** expires the order and gives the spots back.

**Out of scope. Do NOT build these:**

- Authentication: no Spring Security, JWT or passwords. The current user is the `X-User-Id` header.
- Admin APIs. Activities and slots come from seed data.
- Frontend, multiple venues, carts, guest checkout, VAT, tickets.
- **Docker. Do not use it**: no Docker Compose and no Testcontainers. The database is a free cloud PostgreSQL (**Neon**), with one database for development and one for tests.

---

## 2. How to work with me (learning mode)

I am learning while I build. Follow these rules in every session:

1. **I write all SQL myself:** tables, indexes, constraints and seed data. **Never create or edit files in `src/main/resources/db/migration/`.** If the code needs a table or column that does not exist, stop and tell me what to add and why. When I say I added a migration, review it against §6 and tell me what is wrong, but don't fix it yourself.
2. **I did the base setup myself.** Don't restructure `pom.xml` or `application.yml` without asking. Adding a dependency from §3 when a step needs it is fine; just tell me.
3. **Explain, then build, then stop.** Before code that uses a new concept, explain it in simple words: the problem it solves, how the solution works, and a small example from this project. Then write the code in **small parts**. Stop after each part.
4. **My doubts come first.** When I ask a question, answer it before doing anything else. Use simple words and examples from this project, and don't jump ahead. Stopping the coding to explain is fine.
5. **Never start the next part or step without my OK.**
6. **After each part**, tell me: the files you changed, how to try it by hand (curl or Swagger), and the one thing I must understand.
7. **After each step:** run all tests and show the result, give me 3–5 interview questions with short answers (or quiz me if I ask), and update §11–§13.
8. Use only the libraries in §3. Ask before adding anything else.
9. If you need to break a rule in this file, ask me first, then write the reason in §12.
10. Keep the code simple and readable. Add comments only where the reason is not obvious.
11. **Explain in the technical way, in simple English.** Follow §2a every time you explain something. This is strict.

### 2a. How to explain (strict)

**No analogies.**
- Do not compare things to real life: no shops, books, buildings, diaries, restaurants or anything like that.
- Explain the real technical thing directly.
- When I say "explain more", "I didn't understand" or "pay attention to explaining", **do not add another analogy**. Give more **technical detail** instead.

**For every class, annotation, method or config key you use, tell me:**
- **Where it comes from:** the full import line (for example `import org.springframework.web.bind.annotation.RestController;`) and which dependency in `pom.xml` gives it (for example `spring-boot-starter-webmvc`). If it is from the JDK, say so (for example `java.time.Instant`, from Java itself).
- **What it does exactly:** its inputs, its output, and what Spring or Java does with it.
- **Which files in this project are connected to it,** with the full path (for example `src/main/java/com/leisurebook/catalog/ActivityController.java`).
- **Spring "automatic" behaviour:** if something works without code (auto-configuration, naming rules such as `findByActivityIdOrderByStartsAt`, default values), say clearly that Spring does it, and where it is configured or where the default comes from.

**Show the flow:**
- Which file calls which file, in which order. For example:
  `HTTP request → TraceIdFilter → ActivityController.getSlots() → ActivityService.getSlots() → SlotRepository → PostgreSQL → back as SlotResponse JSON`
- Use real values from this project: the seed data, a real request and the real response.

**Explain the code:**
- Explain each new line or block that is not obvious: what it does and why it is needed.
- If there are two ways to do something, say which one we use and why, in one or two lines.

**Language:**
- Simple English. Short sentences. Common words.
- No idioms, no slang, no stylish or fancy phrases (not like "under the hood", "the magic happens", "out of the box", "boils down to").
- When a technical word is needed, explain it the first time it is used.
- The goal is that I understand everything clearly.

**Format: compact but complete.**
- Keep **every key fact**. Remove only extra words, repeated text and side notes. Too long is hard to read; too short misses context. Both are wrong.
- Use a `##` heading per question or topic, and `###` sub-headings for each point inside it.
- Write in **short bullets**, one fact per bullet. No long paragraphs.
- Put the import and the `pom.xml` dependency on **one line**, for example: **Import:** `org.springframework.transaction.annotation.Transactional`, from `spring-boot-starter-data-jpa`.
- Show the flow as a small **code block with arrows**, for example `Controller → Proxy → service method → repository → COMMIT`.
- Use a small **before/after or with/without** code block when it shows why something is needed.
- Use small code examples with real project values (slot 101, `available = 20`, activity 1 Trampoline Park), with a comment on what each line does.
- Keep notes about later steps to one bullet, for example "In Step 2 we will ...".

---

## 3. Tech stack

| Area            | Tools                                                                                                                                                     |
| --------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Core            | Java 21, Spring Boot 3.x (Web, Data JPA, Validation, Actuator), Maven wrapper                                                                             |
| Database        | PostgreSQL on **Neon** (free cloud tier), Flyway (`flyway-core` + `flyway-database-postgresql`). Two databases: `leisurebook_dev` and `leisurebook_test`. |
| Libraries       | springdoc-openapi (Swagger UI), ShedLock (`shedlock-spring` + `shedlock-provider-jdbc-template`, from Step 3), Lombok                                     |
| Testing         | JUnit 5, Mockito, AssertJ, Spring Boot Test. Integration tests run against the **real PostgreSQL test database** (see §8).                                |
| Local run       | No Docker. The app connects to Neon, with connection details in environment variables.                                                                    |
| Optional, later | GitHub Actions (CI, with GitHub's built-in `services: postgres`); outbox with a free cloud RabbitMQ (CloudAMQP), only if I ask                            |

---

## 4. Business rules

| ID  | Rule                                                                                                                                                               |
| --- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| R1  | A slot can be booked only if it **starts in the future** and has **enough free spots**.                                                                            |
| R2  | An order has **1 to 5 items**, with no duplicate `slotId`. Each quantity is between 1 and the activity's `max_per_booking`.                                        |
| R3  | Creating an order **holds the spots at once**. If **any** slot fails, nothing is held and no order is created.                                                     |
| R4  | The customer has `app.order-pay-minutes` (15) to pay. After that the order becomes `EXPIRED` and the spots are given back.                                         |
| R5  | Spots are **never given back twice**, even when two processes try at the same moment.                                                                              |
| R6  | The **server** calculates the price: `lineTotal = unitPrice × quantity`, and `total` is the sum of the line totals. Never trust a price or amount from the client. |
| R7  | A user sees **only their own orders**. Another user's order returns **404, never 403**.                                                                            |
| R8  | `POST /orders` and `POST /orders/{ref}/payments` are **safe to retry** with the `Idempotency-Key` header.                                                          |
| R9  | An order becomes `PAID` **only from a signed webhook**, never from the browser. The same webhook arriving twice is handled once.                                   |
| R10 | If the money arrives **after** the order expired, the order stays `EXPIRED`. Save the payment and log `WARN LATE_PAYMENT refund needed`.                           |

---

## 5. Order state machine

```
PENDING_PAYMENT ──> PAYMENT_PROCESSING ──> PAID
   │      ^                │
   │      └── (failed) ────┤
   ├──> CANCELLED          │
   └──> EXPIRED  <─────────┘   (pay time passed)
```

| From                           | Allowed next statuses                                 |
| ------------------------------ | ----------------------------------------------------- |
| `PENDING_PAYMENT`              | `PAYMENT_PROCESSING`, `CANCELLED`, `EXPIRED`          |
| `PAYMENT_PROCESSING`           | `PAID`, `PENDING_PAYMENT` (payment failed), `EXPIRED` |
| `PAID`, `EXPIRED`, `CANCELLED` | none: these are final                                 |

- `EXPIRED` and `CANCELLED` give the spots back, in the **same transaction** as the status change.
- Every status change writes one row to `order_status_history`.
- Payment statuses: `CREATED`, then `SUCCEEDED` or `FAILED`.

---

## 6. Database (I create these tables; the code must match)

**Conventions:**

- Every `id` is `BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY`.
- Money is `NUMERIC(10,2)`. Times are `TIMESTAMPTZ`, stored in UTC.
- Statuses are `VARCHAR` + `CHECK (status IN (...))`, not PostgreSQL enums.
- Every constraint has a name, for example `slots_available_ck`. Every foreign key we search by has an index.
- Flyway owns the schema. `ddl-auto=validate`. Never edit a migration after it ran; add a new `V<n>`.

**Migration plan:**

| File                           | Tables                                          | Created before |
| ------------------------------ | ----------------------------------------------- | -------------- |
| `V1__catalog_and_users.sql`    | `users`, `activities`, `slots`                  | Base setup     |
| `R__seed_dev_data.sql`         | seed data (repeatable)                          | Base setup     |
| `V2__orders.sql`               | `orders`, `order_items`, `order_status_history` | Step 2         |
| `V3__shedlock.sql`             | `shedlock`                                      | Step 3         |
| `V4__payments_idempotency.sql` | `payments`, `idempotency_keys`                  | Step 4         |
| `V5__webhook_events.sql`       | `webhook_events`                                | Step 5         |

**Tables:**

```
users                                                    (V1)
  id, email VARCHAR(255) NOT NULL, full_name VARCHAR(100) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
  - unique index users_email_uq ON lower(email)

activities                                               (V1)
  id, name VARCHAR(120) NOT NULL, price NUMERIC(10,2) NOT NULL (per person),
  duration_minutes INT NOT NULL, max_per_booking INT NOT NULL,
  active BOOLEAN NOT NULL DEFAULT true, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
  - activities_name_uq UNIQUE(name)
  - CHECKs: price >= 0, duration_minutes > 0, max_per_booking >= 1

slots                                                    (V1)  ⭐ most important table
  id, activity_id BIGINT NOT NULL FK → activities,
  starts_at TIMESTAMPTZ NOT NULL, ends_at TIMESTAMPTZ NOT NULL,
  capacity INT NOT NULL, available INT NOT NULL (free spots)
  - slots_activity_start_uq UNIQUE(activity_id, starts_at)   (also serves as the FK index)
  - slots_available_ck CHECK (available BETWEEN 0 AND capacity)   ← database refuses overbooking
  - CHECKs: capacity > 0, ends_at > starts_at

orders                                                   (V2)
  id, reference VARCHAR(12) NOT NULL (random code used in URLs), user_id BIGINT NOT NULL FK → users,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING_PAYMENT', total NUMERIC(10,2) NOT NULL,
  expires_at TIMESTAMPTZ NOT NULL, version INT NOT NULL DEFAULT 0 (optimistic locking),
  created_at, updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
  - orders_reference_uq UNIQUE(reference)
  - orders_status_ck CHECK (status IN the 5 statuses), CHECK total >= 0
  - index orders_user_idx (user_id, created_at DESC)         ← "my orders"
  - index orders_status_expires_idx (status, expires_at)     ← expiry job

order_items                                              (V2)  middle table orders ↔ slots
  id, order_id BIGINT NOT NULL FK → orders, slot_id BIGINT NOT NULL FK → slots,
  quantity INT NOT NULL (= spots held), unit_price NUMERIC(10,2) NOT NULL (price copied at booking time),
  line_total NUMERIC(10,2) NOT NULL
  - order_items_order_slot_uq UNIQUE(order_id, slot_id)
  - CHECKs: quantity > 0, unit_price >= 0 AND line_total >= 0
  - index order_items_slot_idx (slot_id)

order_status_history                                     (V2)  insert only, never update/delete
  id, order_id BIGINT NOT NULL FK → orders, from_status VARCHAR(20) (NULL for first row),
  to_status VARCHAR(20) NOT NULL, changed_by VARCHAR(50) NOT NULL ('user:1', 'system', 'webhook'),
  reason VARCHAR(200), changed_at TIMESTAMPTZ NOT NULL DEFAULT now()
  - index on order_id

shedlock                                                 (V3)  format required by ShedLock
  name VARCHAR(64) PRIMARY KEY, lock_until TIMESTAMP NOT NULL,
  locked_at TIMESTAMP NOT NULL, locked_by VARCHAR(255) NOT NULL

payments                                                 (V4)
  id, order_id BIGINT NOT NULL FK → orders (not unique: retries allowed),
  provider VARCHAR(20) NOT NULL ('FAKE'), provider_payment_id VARCHAR(100),
  amount NUMERIC(10,2) NOT NULL, status VARCHAR(20) NOT NULL DEFAULT 'CREATED',
  failure_reason VARCHAR(100), created_at, updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
  - payments_provider_id_uq UNIQUE(provider_payment_id)
  - CHECK status IN ('CREATED','SUCCEEDED','FAILED'), CHECK amount >= 0
  - index on order_id

idempotency_keys                                         (V4)  technical table, no FK
  id, user_id BIGINT NOT NULL, idempotency_key VARCHAR(100) NOT NULL,
  request_hash VARCHAR(64) NOT NULL (SHA-256 hex), status VARCHAR(12) NOT NULL DEFAULT 'IN_PROGRESS',
  response_status INT, response_body TEXT, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
  - idempotency_keys_uq UNIQUE(user_id, idempotency_key)
  - CHECK status IN ('IN_PROGRESS','COMPLETED')

webhook_events                                           (V5)  technical table, no FK
  id, event_id VARCHAR(100) NOT NULL, event_type VARCHAR(50) NOT NULL, payload TEXT NOT NULL (raw body),
  status VARCHAR(12) NOT NULL DEFAULT 'RECEIVED', received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  processed_at TIMESTAMPTZ
  - webhook_events_event_uq UNIQUE(event_id)
  - CHECK status IN ('RECEIVED','PROCESSED','IGNORED')
```

**Seed data** (`R__seed_dev_data.sql`, every insert uses `ON CONFLICT DO NOTHING`):

- Users: Sara Ali `sara@test.com` (id 1) and Omar Khan `omar@test.com` (id 2). Two users let us test ownership.
- Activities: Trampoline Park 50.00 (60 min, max 10), Escape Room 120.00 (60 min, max 6), Kids Cooking Class 90.00 (90 min, max 4).
- Slots: every activity at 10:00, 12:00, 14:00, 16:00 and 18:00 **Asia/Dubai time**, for the next 14 days, capacity 20 and available 20. That is 210 rows.

---

## 7. Code structure

```
com.leisurebook
 ├─ common        ApiException, global error handler, traceId filter, @CurrentUser resolver, helpers
 ├─ catalog       Activity, Slot, User (+ repositories, services, controllers, DTOs)
 ├─ order         Order, OrderItem, OrderStatus, OrderStatusHistory, OrderService, expiry job
 ├─ payment       Payment, PaymentGateway (interface), FakeGateway, PaymentService
 ├─ idempotency   IdempotencyKey, IdempotencyService
 └─ webhook       webhook controller, SignatureVerifier, webhook handler
```

- Layers: **controller → service → repository.** Controllers stay thin. Business logic goes in services.
- **A package may call another package's service, never its repository.**
- DTOs are Java `record`s, kept in the package that owns them. **Never return an entity from a controller.**

---

## 8. Coding conventions

- **Money:** `BigDecimal`, rounded with `setScale(2, RoundingMode.HALF_UP)`. Never use `double` or `float`.
- **Time:** `Instant` in Java. Slot times in API responses use the venue zone (`app.timezone`, for example `2026-11-28T10:00:00+04:00`). All other times are UTC (`...Z`).
- **JPA:** `@ManyToOne(fetch = LAZY)` on every child. `@OneToMany(mappedBy = "order", cascade = ALL)` only on `Order.items`. `@Enumerated(EnumType.STRING)`. `@Version` on `Order`. `@Column(columnDefinition = "text")` for TEXT columns. `open-in-view: false`.
- **Transactions:** `@Transactional` on service methods, never on controllers. Remember that a call to a method in the **same class** skips the Spring proxy, so it gets no transaction.
- **Concurrency:** protect shared state in the **database** (atomic conditional updates, unique constraints, `@Version`), never with `synchronized`.
- **Random codes:** `SecureRandom`.
- **Tests:** integration tests use the **real PostgreSQL test database** (`TEST_DB_URL`, `TEST_DB_USER`, `TEST_DB_PASSWORD`), never H2.
  - Test config is in `src/test/resources/application.yml`. If `TEST_DB_URL` is missing, the tests must **fail**: never fall back to the dev database.
  - Before the test run, Flyway runs `clean()` and then `migrate()`, through a test-only `FlywayMigrationStrategy` bean, with `spring.flyway.clean-disabled: false` **only in the test config**.
  - Before each test, a shared base class truncates the order, payment and event tables (`TRUNCATE ... RESTART IDENTITY CASCADE`) and resets `slots.available = capacity`. Tests create the data they need, for example a slot with 1 free spot.
  - Name tests after behaviour, for example `tenPeopleWantTheLastSpot_onlyOneWins`. All tests must pass before a step is done.
- **Logging:** SLF4J, with the traceId in every line (via the MDC).

---

## 9. API conventions

- Prefix `/api/v1`, except `/actuator/**`, `/fake-gateway/**` and `/webhooks/**`.
- **Current user:** order and payment endpoints read `X-User-Id` through a `@CurrentUser Long userId` argument resolver. Missing, not a number, or an unknown user → `401 UNAUTHORIZED`.
- `Idempotency-Key` header required on `POST /orders` and `POST /orders/{ref}/payments` (from Step 4).
- Paging: `?page=0&size=10`.
- **Error shape** (always):
  ```json
  {
    "errorCode": "SLOT_FULL",
    "message": "Slot 101 has only 2 free spots.",
    "traceId": "b7e3c1a9f2d84e10",
    "details": []
  }
  ```
  For validation errors, `details` is `[{ "field": "...", "message": "..." }]`.

| HTTP | errorCode                                                                           |
| ---- | ----------------------------------------------------------------------------------- |
| 400  | `VALIDATION_FAILED`, `IDEMPOTENCY_KEY_MISSING`                                      |
| 401  | `UNAUTHORIZED`                                                                      |
| 403  | `INVALID_SIGNATURE`                                                                 |
| 404  | `NOT_FOUND` (also for another user's order)                                         |
| 409  | `SLOT_FULL`, `INVALID_STATE_TRANSITION`, `CONCURRENT_UPDATE`, `REQUEST_IN_PROGRESS` |
| 410  | `ORDER_EXPIRED`                                                                     |
| 422  | `SLOT_NOT_BOOKABLE`, `QUANTITY_INVALID`, `IDEMPOTENCY_KEY_REUSED`                   |
| 500  | `INTERNAL_ERROR` (log the full stack trace)                                         |

**Endpoints:**

| #   | Endpoint                                                                | Step                        |
| --- | ----------------------------------------------------------------------- | --------------------------- |
| A01 | `GET /actuator/health`                                                  | Setup                       |
| A02 | `GET /api/v1/activities`                                                | 1                           |
| A03 | `GET /api/v1/activities/{id}`                                           | 1                           |
| A04 | `GET /api/v1/activities/{id}/slots?date=YYYY-MM-DD`                     | 1                           |
| A05 | `POST /api/v1/orders`                                                   | 2 (idempotency added in 4)  |
| A06 | `GET /api/v1/orders/{reference}`                                        | 2                           |
| A07 | `GET /api/v1/me/orders?page=0&size=10`                                  | 2                           |
| A08 | `POST /api/v1/orders/{reference}/cancel`                                | 3                           |
| A09 | `POST /api/v1/orders/{reference}/payments`                              | 4                           |
| A10 | `GET /fake-gateway/pay/{providerPaymentId}?outcome=success\|fail`       | 4 (stub), 5 (sends webhook) |
| A11 | `POST /webhooks/fake-gateway` (header `X-Signature: t=<unix>,v1=<hex>`) | 5                           |

---

## 10. Config keys (`application.yml`)

```yaml
spring:
  datasource:
    url: ${DB_URL} # jdbc:postgresql://<neon-host>/leisurebook_dev?sslmode=require
    username: ${DB_USER}
    password: ${DB_PASSWORD}
app:
  timezone: Asia/Dubai
  currency: AED
  order-pay-minutes: 15
  base-url: http://localhost:8080
payment:
  provider: fake
  webhook-secret: change-me-dev-secret
```

Bind `app.*` and `payment.*` with `@ConfigurationProperties` records. Never hard-code these values. **Never put a real password in a file that is committed to git.**

---

## 11. Progress

- [x] Base setup (done by me): project, Neon databases, `application.yml`, V1 + seed
- [x] Step 1: Catalog APIs + foundations (errors, traceId, current user, test base). 11 tests pass.
- [x] Step 2: No double booking (atomic hold, orders, concurrency test). A05, A06, A07. 15 tests pass (2026-12-09).
- [ ] Step 3: Order lifecycle (state machine, optimistic locking, expiry job, cancel)
- [ ] Step 4: Idempotent payments + PaymentGateway interface
- [ ] Step 5: Signed, deduplicated webhooks
- [ ] Step 6: Prove the indexes with `EXPLAIN ANALYZE` (main item, not optional)
  - Load a few thousand test orders into the **test** database (never dev).
  - Measure the expiry-job query (`orders_status_expires_idx`) and the "my orders" query (`orders_user_idx`), first **without** the index, then **with** it.
  - Save the real plans and times (for example `Seq Scan 12 ms → Index Scan 0.3 ms`) in `docs/index-benchmark.md`.
  - Goal: a true, measured resume bullet about indexing that I can explain in an interview.
- [ ] Step 7: README + final review
- [ ] Optional: CI (GitHub Actions)
- [ ] Optional: Outbox + RabbitMQ

**Current step:** Step 2 is done. Next: Step 3 (waiting for my OK, and for `V3__shedlock.sql`). Open: decide on the inactive-activity line in `docs/api-reference.md` (remove it, or add the check).

**Daily log:** `docs/progress-log.md`. Claude adds a dated entry (Built, Fixed, Learned, Open items, Next) at the end of each part, step or day of work. When I ask "what is done so far?", answer from this log.

**Learning notes:** `docs/learning.md`. All learning by topic, in simple English, with revision questions. Claude adds the new topics at the end of each part.

---

## 12. Decisions & notes

<!-- Claude adds short dated notes here: decisions made, rules changed and why, known gaps. -->

- **2026-11-26: Credentials in `.env`, not Windows environment variables.** The DB values (`DB_*` and `TEST_DB_*`) are in a `.env` file in the project root. It is listed in `.gitignore`, so it is never committed. `application.yaml` loads it with `spring.config.import: optional:file:.env[.properties]`. The test config in Step 1 must load it the same way, and must still **fail** if `TEST_DB_URL` is missing.
- **2026-11-26: Spring Boot 4.2.0, not 3.x.** The project was generated with Boot 4.2.0. springdoc-openapi 3.2.1 matches it. The starters have Boot 4 names (`spring-boot-starter-webmvc`, `spring-boot-starter-flyway` and others), and some packages differ from Boot 3 (for example `org.springframework.boot.hibernate.autoconfigure`). Use Boot 4 APIs.
- **2026-11-26: The config file is `application.yaml`**, not `application.yml`.
- **2026-11-26: V1 and `R__seed_dev_data.sql` were written by Claude at my request** (an exception to §2 rule 1). I went through every line: CREATE TABLE, named constraints, `lower(email)` unique index, `ON CONFLICT DO NOTHING`, and the slot query (`CROSS JOIN` + `generate_series` + `AT TIME ZONE`). From V2 on, I write the SQL myself again.
- **2026-11-27: §2a "Format: compact but complete" added by Claude at my request** (an exception to the "only §11–§13" rule). Long answers were hard to read, and very short ones dropped key facts. The format that worked: headings per question, short bullets, one-line imports, arrow flows, with/without examples.
- **2026-12-01: Real database names are `neondb` (dev) and `testdb` (test)**, not `leisurebook_dev` / `leisurebook_test` (§3).
- **2026-12-01: The test config is `src/test/resources/application.yaml`**, not `.yml` (§8). Same name as the main file, so it replaces it in tests.
- **2026-12-01: Spring Boot 4 brings JUnit 6**, not JUnit 5 (§3). Tests are written the same way (`org.junit.jupiter.api`).
- **2026-12-01: Extra error codes from Spring web errors.** `GlobalExceptionHandler` uses the HTTP status name for Spring's own errors, for example 405 `METHOD_NOT_ALLOWED` (not in the §9 table). A 400 from Spring uses `VALIDATION_FAILED`.
- **2026-12-01: `TraceIdFilter` reuses a client `X-Trace-Id`** only if it matches `[A-Za-z0-9-]{1,64}` (prevents fake log lines), else creates 16 hex characters. It also logs one INFO line per request (`GET /path -> status (ms)`), so the traceId of a successful request can be found in the log.
- **2026-12-01: `@CurrentUser` is an argument resolver, not a filter.** A filter would run on public URLs, and its exceptions do not reach `GlobalExceptionHandler`. The resolver (`common`) calls `UserService.exists` (`catalog`), never `UserRepository`.
- **2026-12-01: Test setup.** Every integration test extends `IntegrationTestBase` and adds no setup of its own, so Spring starts the app once (context caching). Test-only controllers are top-level classes in `src/test` (found by component scan), not nested classes with `@Import`. Tests compute dates from `LocalDate.now(Asia/Dubai)`, never fixed dates.
- **2026-12-01: `TEST_DB_URL` missing → tests fail.** `${TEST_DB_URL}` has no default value in the test config, so Spring cannot start. There is no fallback to the dev database. (By design; not tried by hand, because that needs `TEST_DB_URL` removed from `.env`.)
- **2026-12-07: `V2__orders.sql` was written by Claude at my request** (an exception to §2 rule 1, like V1). Claude reviewed it against §6: it matches. Extra: CHECKs on `from_status` / `to_status`.
- **2026-12-08: Part 2e (tests) skipped for now, at my request** (an exception to §8 "all tests must pass before a step is done"). The 11 Step 1 tests still pass. Step 2 is not marked done until the 2e tests exist and pass. A05–A07 were tried by hand on `testdb`.
- **2026-12-08: `SlotService` in `catalog`.** `OrderService` calls `SlotService.getSlot` / `tryHold` / `release`, never `SlotRepository` (§7). `tryHold` returns `boolean` (row count == 1).
- **2026-12-08: `OrderItem.slot` is `@ManyToOne Slot`; `Order.userId` is a plain `Long`.** The response needs slot data; the order flow never needs user data.
- **2026-12-08: A07 returns `OrderSummaryResponse` (no items) inside `common/PageResponse`** (not Spring's `Page` JSON). `size` is 1–50.
- **2026-12-08: `GlobalExceptionHandler` additions.** `DataIntegrityViolationException` with `slots_available_ck` → 409 `SLOT_FULL` (safety net). `HandlerMethodValidationException` (`@Min` / `@Max` on parameters) → 400 with `details`.
- **2026-12-09: Part 2e done.** `IntegrationTestBase` now also runs `TRUNCATE order_status_history, order_items, orders RESTART IDENTITY CASCADE` (later steps add their tables to this line). `OrderConcurrencyTest` calls `OrderService` directly from 10 threads, not MockMvc: the race is in the service and the database, not in HTTP. The "break it on purpose" demo (`noRollbackFor`) was skipped at my request to save time.
- **2026-12-09: Faster pace from Step 3 on, at my request.** One short explanation per step, then the code for the whole step, tests, and a short summary. Split into parts only when a concept is hard.
- **2026-12-07: New Step 6 added: prove the indexes with `EXPLAIN ANALYZE`.** The README step is now Step 7. Reason: a resume claim about indexing must be backed by real before/after numbers from this project, not general words such as "significantly faster". Only claims that this project really proves go on the resume, under "Projects", never under a job.

---

## 13. Topics

**Learned:**

<!-- topics I said I understand -->

- Flyway: V files run once and are never edited, R files run again when they change, `flyway_schema_history`, checksums
- `DROP SCHEMA public CASCADE; CREATE SCHEMA public;` to reset the dev database
- `CROSS JOIN` (every combination) vs `INNER JOIN` (only matching rows)
- `generate_series(start, end, step)`
- `TIMESTAMPTZ` stores UTC. `AT TIME ZONE` converts. Slot times are sent to the API in Dubai time.
- Java `Instant.atZone(ZoneId)` → `ZonedDateTime` → `.toOffsetDateTime()`
- Layers (controller → service → repository), entity vs DTO record, constructor injection
- JPA entities, `FetchType.LAZY`, N+1, `open-in-view: false`, `LazyInitializationException`
- `@Transactional` and the proxy, persistence context, dirty checking, `readOnly = true`
- Spring Data derived queries (`findByActivityIdAndStartsAt...`), `existsById`, `Optional.orElseThrow`
- `@ConfigurationProperties` records + `@Validated`, `.env` import
- Dubai day → UTC half-open range
- `ApiException` + `@RestControllerAdvice` / `@ExceptionHandler`
- traceId: Tomcat threads, MDC per thread, `OncePerRequestFilter`, `finally` + `MDC.remove`, `X-Trace-Id` header
- Annotations (`@Target`, `@Retention(RUNTIME)`), `HandlerMethodArgumentResolver`, `WebMvcConfigurer`
- Filter vs argument resolver: where errors go (`GlobalExceptionHandler` only sees errors inside `DispatcherServlet`)
- Tests: MockMvc, `jsonPath`, `FlywayMigrationStrategy`, `@TestConfiguration`, context caching, `@BeforeEach`, `JdbcTemplate`
- Check-then-act race, conditional `UPDATE ... WHERE available >= :qty`, row locks, re-check after the wait (`READ COMMITTED`)
- Why `synchronized` fails (one JVM; released before the proxy COMMIT), `SELECT ... FOR UPDATE`, deadlocks + sorted ids
- Rollback on `RuntimeException` through the proxy; joining a transaction (`REQUIRED`)
- `@Enumerated(STRING)`, `@Version`, `@CreationTimestamp` / `@UpdateTimestamp`, `@OneToMany(mappedBy, cascade = ALL)`, `addItem` setting both sides
- `@Modifying` + `@Query(nativeQuery = true)` + `@Param`, row count as the result
- `@Valid` on nested records, `@ResponseStatus(CREATED)`, `SecureRandom`
- Java streams: `stream`, `map`, `distinct`, `count`, `sorted`, `toList`; lambdas; method references `::`; `Comparator.comparing`
- IDOR and 404 vs 403; paging with `Pageable` / `PageRequest`, `LIMIT` / `OFFSET` + `COUNT`; `@Min` / `@Max` on `@RequestParam`
- How tests run: `<scope>test</scope>`, `spring-boot-starter-test` (JUnit, AssertJ, MockMvc, JsonPath), Surefire finds classes by name (`*Test`), PREPARE → SEND → CHECK
- Test isolation: `TRUNCATE ... RESTART IDENTITY CASCADE`, keep seed data; check the database, not only the JSON
- `jdbc.queryForObject` / `queryForList`, AssertJ `assertThat`, text blocks `"""` + `.formatted()`
- Concurrency test: `ExecutorService`, `Callable`, `Future.get`, `CountDownLatch` as a start gate

**Still unclear / revisit:**

<!-- topics I struggled with, to review before interviews -->
- `Order.addItem`: why both sides are set (`item.order` and `order.items`) and how cascade saves the items
- Java streams and `::` (first time in Part 2c)
- Paging: `LIMIT` / `OFFSET` and the extra `COUNT` query
