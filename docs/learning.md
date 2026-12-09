# LeisureBook: my learning notes

Everything I have learned so far, grouped by topic, in simple English.
Each topic uses real code and values from this project.
Last updated: 2026-12-09 (Part 2e: how tests work, TRUNCATE reset).
The sections follow the order the code was built: Part 1a → 1b → 1c → 1d → 1e → 1f → Step 2.

**Contents**

1. [Project layers](#1-project-layers) (overview)
2. [Spring beans and constructor injection](#2-spring-beans-and-constructor-injection) (overview)
3. [Flyway (database migrations)](#3-flyway-database-migrations) (base setup)
4. [SQL I used in V1 and the seed](#4-sql-i-used-in-v1-and-the-seed) (base setup)
5. [Configuration: application.yaml, .env, properties records](#5-configuration-applicationyaml-env-properties-records) (Part 1a)
6. [JPA entities](#6-jpa-entities) (Part 1a)
7. [Lombok](#7-lombok) (Part 1a)
8. [Spring Data repositories](#8-spring-data-repositories) (Part 1a)
9. [LAZY loading, N+1, open-in-view](#9-lazy-loading-n1-open-in-view) (Part 1a/1b)
10. [Transactions and the persistence context](#10-transactions-and-the-persistence-context) (Part 1b)
11. [Entity vs DTO](#11-entity-vs-dto) (Part 1b)
12. [Controllers](#12-controllers) (Part 1b)
13. [Time zones: Dubai date to UTC range (A04)](#13-time-zones-dubai-date-to-utc-range-a04) (Part 1b)
14. [Error handling](#14-error-handling) (Part 1c)
15. [Request tracing: traceId, threads, MDC, filter](#15-request-tracing-traceid-threads-mdc-filter) (Part 1d)
16. [Current user: @CurrentUser and the argument resolver](#16-current-user-currentuser-and-the-argument-resolver) (Part 1e)
17. [Tests so far](#17-tests-so-far) (Part 1f)
18. [Stopping double booking: race, locks, rollback](#18-stopping-double-booking-race-locks-rollback-step-2-concepts) (Step 2 concepts)
19. [Order entities](#19-order-entities-part-2a) (Part 2a)
20. [Atomic hold: tryHold and release](#20-atomic-hold-tryhold-and-release-part-2b) (Part 2b)
21. [Create an order: POST /api/v1/orders](#21-create-an-order-post-apiv1orders-part-2c-a05) (Part 2c)
22. [Read orders: A06 one order, A07 my orders](#22-read-orders-a06-one-order-a07-my-orders-part-2d) (Part 2d)
23. [The 11 endpoints of the project](#23-the-11-endpoints-of-the-project) (overview)
24. [Revision questions](#24-revision-questions)

---

## 1. Project layers

### The three layers
- **Controller:** HTTP only. It reads the path, query and body, calls a service, and returns a DTO. No business rules.
- **Service:** business logic and `@Transactional`. Example: "an activity that is not active returns 404".
- **Repository:** database only. It runs SQL through Spring Data JPA.

```
HTTP GET /api/v1/activities/1
 → ActivityController.getActivity(1)
 → ActivityService.getActivity(1)          (transaction starts)
 → ActivityRepository.findByIdAndActiveTrue(1)
 → PostgreSQL: SELECT ... FROM activities WHERE id = 1 AND active = true
 → Activity entity → ActivityResponse record (transaction ends)
 → JSON {"id":1,"name":"Trampoline Park","price":50.00,"durationMinutes":60,"maxPerBooking":10}
```

### Package rules (CLAUDE.md §7)
- A package may call another package's **service**, never its **repository**.
- Controllers never return entities. They return DTO records.

### Component scanning
- `@SpringBootApplication` scans its own package and all sub-packages for `@Service`, `@RestController` and other components.
- This is why `LeisurebookApplication` must be in `com.leisurebook`, not `com.leisurebook.leisurebook`. Then `com.leisurebook.catalog`, `.common` and `.payment` are found.

---

## 2. Spring beans and constructor injection

### What a bean is
- A **bean** is an object that **Spring creates at startup** and keeps until the app stops.
- Spring creates a bean for:
  - each class marked `@RestController`, `@Service`, `@Component`, `@Configuration` or `@RestControllerAdvice`;
  - each repository interface (Spring creates the class that implements it);
  - each `@ConfigurationProperties` record (`AppProperties`, `PaymentProperties`).
- By default there is **one object per class**. All requests use the same `ActivityService` object.

### Constructor injection
```java
public ActivityController(ActivityService activityService) {
    this.activityService = activityService;
}
```
- **Spring does automatically:** when a class has one constructor, Spring calls it and passes in the beans it already created. No `@Autowired` is needed.
- The field is `final`, so it can never be null or changed.
- Chain in this project: `ActivityController` ← `ActivityService` ← `ActivityRepository`, `SlotRepository`, `AppProperties`.

### Lifecycle: beans vs per-request objects
| Object | Created | Lives |
| --- | --- | --- |
| `ActivityController`, `ActivityService`, repositories, `GlobalExceptionHandler`, `AppProperties` | Once, at startup, by Spring (beans) | Until the app stops. All requests share it |
| `Activity`, `Slot` entities | For each query, by Hibernate | Until the request is finished with them |
| `ActivityResponse`, `SlotResponse`, `ApiErrorResponse` | For each request, by our `from(...)` / `build(...)` code | Until Jackson has written the JSON |
| `ApiException` | For each failed request, by `throw` | Until `GlobalExceptionHandler` has handled it |

---

## 3. Flyway (database migrations)

### What it is
- **Import/dependency:** `spring-boot-starter-flyway` + `flyway-database-postgresql` (PostgreSQL support).
- Flyway runs the SQL files in `src/main/resources/db/migration/` when the app starts, before Hibernate.
- Spring Boot starts Flyway automatically when the dependency is present. No code needed.

### V files and R files
- **`V1__catalog_and_users.sql`**: a versioned file. It runs **once**, in version order (V1, V2, ...).
- **`R__seed_dev_data.sql`**: a repeatable file. It runs again **every time its content changes**, after all V files.
- Never edit a V file after it ran. To change the schema, add a new `V<n>` file.

### flyway_schema_history and checksums
- Flyway creates the table `flyway_schema_history`. One row per file that ran: version, file name, checksum, success.
- **Checksum:** a number calculated from the file content.
- On start, Flyway recalculates the checksum of each V file. If it differs from the saved one, the app **fails** with a validation error. This protects against editing a V file that already ran.
- For an R file, a new checksum means "run it again".
- This is why the seed has a comment `Last refreshed: 2026-11-26`: changing the date changes the checksum, so Flyway runs the seed again and creates new slots.

### Reset the dev database
```sql
DROP SCHEMA public CASCADE;   -- deletes all tables, including flyway_schema_history
CREATE SCHEMA public;         -- empty schema; on next start Flyway runs V1 and the seed again
```

### ddl-auto: validate
- `spring.jpa.hibernate.ddl-auto: validate` in `application.yaml`.
- Flyway **creates** tables. Hibernate only **checks** that each entity matches its table. If a column is missing or has the wrong type, the app does not start.

---

## 4. SQL I used in V1 and the seed

### Named constraints
- Every constraint has a name, for example `slots_available_ck`.
- When a constraint is broken, PostgreSQL puts the name in the error. Later, Java code can read the name and know which rule failed.

### The most important constraint
```sql
CONSTRAINT slots_available_ck CHECK (available BETWEEN 0 AND capacity)
```
- The database itself refuses overbooking. If slot 101 has `available = 2` and an `UPDATE` tries to make it `-1`, PostgreSQL rejects it.

### Case-insensitive unique email
```sql
CREATE UNIQUE INDEX users_email_uq ON users (lower(email));
```
- The index stores `lower(email)`. So `Sara@test.com` and `sara@test.com` count as the same email.

### ON CONFLICT DO NOTHING
```sql
INSERT INTO activities (name, price, duration_minutes, max_per_booking) VALUES
    ('Trampoline Park', 50.00, 60, 10)
ON CONFLICT (name) DO NOTHING;   -- row already exists → skip it, no error
```
- This makes the seed safe to run many times.

### CROSS JOIN vs INNER JOIN
- **`CROSS JOIN`:** every row of table A with every row of table B. 3 activities × 14 days × 5 hours = **210 slot rows**.
- **`INNER JOIN`:** only pairs that match the `ON` condition, for example `slots.activity_id = activities.id`.

### generate_series(start, end, step)
```sql
generate_series(0, 13)      -- 0, 1, 2, ..., 13   (14 days)
generate_series(10, 18, 2)  -- 10, 12, 14, 16, 18 (5 start hours)
```
- A PostgreSQL function that returns one row per number.

---

## 5. Configuration: application.yaml, .env, properties records

### The .env file
- `src/main/resources/application.yaml` has `spring.config.import: optional:file:.env[.properties]`.
- Spring reads `.env` in the project root as a `.properties` file. `optional:` means "no error if the file is missing".
- `${DB_URL}` in the YAML is replaced with the value from `.env`.
- `.env` is in `.gitignore`, so passwords are never committed.

### Test config
- `src/test/resources/application.yaml` has the **same file name** as the main config. In tests, it **replaces** the main file. It uses `TEST_DB_URL`, `TEST_DB_USER`, `TEST_DB_PASSWORD`.
- If `TEST_DB_URL` is missing, `${TEST_DB_URL}` cannot be resolved and the tests fail. They never fall back to the dev database.

### @ConfigurationProperties records
- **The problem:** `ActivityService` needs the zone `Asia/Dubai`. Two bad choices without a record:
  ```java
  ZoneId zone = ZoneId.of("Asia/Dubai");   // hard-coded: CLAUDE.md §10 forbids it
  @Value("${app.timezone}") String tz;     // every class reads the yaml by its own string key; a typo is found late
  ```
- **The fix:** one record holds all `app.*` values. Spring fills it once at startup and checks it. A class that needs a value asks for the record in its constructor.
- A Java **`record`** has final fields. Java writes the constructor and the read methods. The read method is `timezone()`, **not** `getTimezone()`.
- **Import:** `org.springframework.boot.context.properties.ConfigurationProperties`, from Spring Boot core (included in every starter).
- `AppProperties` (`src/main/java/com/leisurebook/common/AppProperties.java`) is filled from `app.*`. `PaymentProperties` (`src/main/java/com/leisurebook/payment/PaymentProperties.java`) from `payment.*`.
- `@ConfigurationPropertiesScan` on `LeisurebookApplication` finds these records and creates them as beans.
- **Spring does automatically:**
  - Name binding: the YAML key `order-pay-minutes` fills the record field `orderPayMinutes`.
  - Type conversion: the text `Asia/Dubai` becomes a `ZoneId`.
- Any service can receive `AppProperties` through its constructor. Example: `ActivityService` uses `appProperties.timezone()`.

### Validation at start
- **Import:** `org.springframework.validation.annotation.Validated` (Spring), and `jakarta.validation.constraints.NotBlank`, `NotNull`, `Positive`, from `spring-boot-starter-validation`.
- `@Validated` on the record makes Spring check the constraints when the app starts.
- If `app.currency` is empty or `order-pay-minutes` is `0`, the **app refuses to start**. A config mistake is found at once, not later in a request.

### Startup flow
```
application.yaml → @ConfigurationPropertiesScan finds AppProperties
  → Spring Boot binds app.* → converts the types → @Validated checks the rules
  → one AppProperties bean → passed into the ActivityService constructor
```
- `PaymentProperties` works the same way for `payment.*`. Nothing uses it yet; in Step 5 the webhook check reads `webhookSecret()`.

---

## 6. JPA entities

### What an entity is
- A Java class that Hibernate maps to one table. One object = one row.
- **Import:** `jakarta.persistence.*`, from `spring-boot-starter-data-jpa` (it brings Hibernate).

### Annotations in `Slot.java`
```java
@Entity                       // Hibernate manages this class
@Table(name = "slots")        // the table name
public class Slot {
    @Id                                                  // primary key
    @GeneratedValue(strategy = GenerationType.IDENTITY)  // the database creates the id (GENERATED ALWAYS AS IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)   // many slots → one activity; load the activity only when needed
    @JoinColumn(name = "activity_id")    // the foreign key column
    private Activity activity;

    private Instant startsAt;            // column starts_at
    private int available;               // column available
}
```

### Column names
- **Spring Boot does automatically:** it sets Hibernate's naming strategy that turns camelCase into snake_case. So `startsAt` → `starts_at`, `maxPerBooking` → `max_per_booking`. No `@Column(name = ...)` needed.

### Columns the database fills
```java
@Column(insertable = false, updatable = false)
private Instant createdAt;   // DEFAULT now() in SQL; Hibernate never writes it
```

### Table name `users`
- `user` is a reserved word in PostgreSQL. So the table is `users`, and the entity has `@Table(name = "users")`.

### No-argument constructor
- Hibernate creates the object first, then fills the fields. So it needs a constructor with no arguments.
- We make it `protected` (Lombok `@NoArgsConstructor(access = AccessLevel.PROTECTED)`) so our own code cannot create an empty entity by mistake.

---

## 7. Lombok

- **Import:** `lombok.Getter`, `lombok.NoArgsConstructor`, from the `lombok` dependency. Lombok writes code at compile time.
- **`@Getter`:** creates `getId()`, `getAvailable()` and the others.
- **No `@Setter` on `Slot`:** `available` must change only through a safe SQL `UPDATE` (Step 2). Without setters, Java code cannot do `slot.setAvailable(...)`.
- **No `@Data` on entities:** its `toString()`, `equals()` and `hashCode()` read every field, including lazy ones. That can run hidden SQL or throw `LazyInitializationException`.

---

## 8. Spring Data repositories

### JpaRepository
- **Import:** `org.springframework.data.jpa.repository.JpaRepository`, from `spring-boot-starter-data-jpa`.
- `interface ActivityRepository extends JpaRepository<Activity, Long>`: entity type `Activity`, id type `Long`.
- **Spring does automatically:** it creates the class that implements the interface at start. We write no implementation.
- We get `findById`, `findAll`, `save`, `count` and more for free.

### Derived queries (method names become SQL)
| Method | SQL that Spring builds |
| --- | --- |
| `findByActiveTrueOrderByIdAsc()` | `WHERE active = true ORDER BY id` |
| `findByIdAndActiveTrue(id)` | `WHERE id = ? AND active = true` |
| `findByActivityIdAndStartsAtGreaterThanEqualAndStartsAtLessThanOrderByStartsAtAsc(activityId, from, to)` | `WHERE activity_id = ? AND starts_at >= ? AND starts_at < ? ORDER BY starts_at` |

- `ActivityId` means "the `id` of the `activity` field", so the SQL uses the `activity_id` column.
- If a name is wrong (for example a field that does not exist), the app fails at start.

### Optional and orElseThrow
- **Import:** `java.util.Optional`, from Java itself.
- `findByIdAndActiveTrue` returns `Optional<Activity>`: an object that holds **one value or nothing**.
```java
activityRepository.findByIdAndActiveTrue(999)
    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Activity 999 not found."));
```
```
findByIdAndActiveTrue(1)      Optional[Activity 1]  → orElseThrow returns the Activity
findByIdAndActiveTrue(999)    Optional.empty        → orElseThrow throws the ApiException
```
- `() -> new ApiException(...)` is a small function (a **lambda**). `orElseThrow` calls it **only when the Optional is empty**, takes the exception it creates, and throws it.

### Lifecycle
- Spring creates **one** object per repository at startup (a bean). Only services call it, never controllers (CLAUDE.md §7).

---

## 9. LAZY loading, N+1, open-in-view

### FetchType.LAZY
- With LAZY, `slot.getActivity()` returns a **proxy**: an object that has only the id (1).
- The first call to another getter, for example `getName()`, runs `SELECT ... FROM activities WHERE id = 1`.
- **JPA default for `@ManyToOne` is EAGER** (always load). So we write `fetch = LAZY` ourselves (CLAUDE.md §8).

### The N+1 problem
```
1 query:  SELECT * FROM slots WHERE ...            → 5 slots
+5 queries: SELECT * FROM activities WHERE id = ?   → one per slot, when we call slot.getActivity().getName()
```
- Fix: load everything in one query with `join fetch` in JPQL, or with `@EntityGraph`.

### No @OneToMany from Activity to slots
- `activity.getSlots()` would load all 70 slots of the activity (14 days × 5).
- The repository query loads only the 5 slots of one date.

### open-in-view: false
- Set in `application.yaml`: `spring.jpa.open-in-view: false`.
- The database session (the `EntityManager`) is open **only during the transaction** in the service.
- Result: no hidden SQL in the controller or while Jackson writes JSON.
- If code touches an unloaded lazy field after the transaction ended → **`LazyInitializationException`**. This is why the service turns entities into DTOs **inside** the transaction.

---

## 10. Transactions and the persistence context

### @Transactional
- **Import:** `org.springframework.transaction.annotation.Transactional`, from `spring-boot-starter-data-jpa`.
- Spring gives the controller a **proxy** of `ActivityService`, not the real object.
```
Controller → Proxy: BEGIN → real ActivityService.getSlots() → Proxy: COMMIT (or ROLLBACK on exception)
```
- Put it on **service** methods, never on controllers.
- A call to a method in the **same class** (`this.otherMethod()`) skips the proxy, so it gets no new transaction.
- Each repository method has its own small transaction by default. `@Transactional` on the service makes the **whole business action** one transaction.

### readOnly = true
- All methods in `ActivityService` use `@Transactional(readOnly = true)`.
- Hibernate skips dirty checking and never sends `UPDATE`. The connection is marked read-only.

### Persistence context and dirty checking
- The **persistence context** is the set of entities Hibernate has loaded in the current transaction.
- Hibernate keeps a **snapshot** of the loaded values.
- At commit it compares each entity with its snapshot. If a field changed, Hibernate sends `UPDATE` itself. This is **dirty checking**.

---

## 11. Entity vs DTO

- **Entity** (`Activity`): maps a table row. Has every column, including `active` and `createdAt`. Hibernate manages it.
- **DTO record** (`ActivityResponse`): only the fields the API shows. Plain Java, no Hibernate.
- A Java `record` creates the constructor, getters, `equals`, `hashCode` and `toString` for us. Its fields cannot change.
- **Never return an entity from a controller:**
  - it shows internal columns,
  - Jackson may touch lazy fields → hidden SQL or `LazyInitializationException`,
  - a change in the table would change the API.
- Each DTO has a static `from(...)` method that copies values from the entity:
```java
static ActivityResponse from(Activity activity) {
    return new ActivityResponse(activity.getId(), activity.getName(), activity.getPrice(),
            activity.getDurationMinutes(), activity.getMaxPerBooking());
}
```
- In A02 the service maps a whole list:
  ```java
  .map(ActivityResponse::from)   // a method reference; same as: .map(a -> ActivityResponse.from(a))
  ```
- The DTO is built **inside** the service's transaction (see "LAZY loading, N+1, open-in-view").

---

## 12. Controllers

### Annotations in `ActivityController`
- **Import:** `org.springframework.web.bind.annotation.*`, from `spring-boot-starter-webmvc`.
- `@RestController`: every method's return value is written as JSON (by Jackson) into the response body.
- `@RequestMapping("/api/v1/activities")`: the URL prefix for all methods in the class.
- `@GetMapping("/{id}")`: this method handles `GET /api/v1/activities/{id}`.
- `@PathVariable Long id`: takes `1` from `/activities/1` and converts it to `Long`.
- `@RequestParam LocalDate date`: takes `?date=2026-11-30`. It is required by default.
- `@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)` (import `org.springframework.format.annotation.DateTimeFormat`): the text must be `YYYY-MM-DD`.
- A controller has **no business logic and no SQL**. It only turns an HTTP request into a Java method call.

### Spring does automatically
- **Routing:** at startup, Spring MVC reads every `@GetMapping`. For `GET /api/v1/activities/1` it picks `getActivity`.
- **Type conversion:** the text `"1"` becomes `Long 1`. If the text is `abc`, the conversion fails → 400 (section "Error handling").
- **JSON:** **Jackson** (a library inside `spring-boot-starter-webmvc`) turns the returned record into JSON. Each record field name becomes one JSON key. A `List` becomes a JSON array (A02).
- The status is always **200** when the method returns normally. For other statuses we need `ResponseEntity` (section "Error handling").
- Constructor injection: see section "Spring beans and constructor injection".

### The full flow of A03
```
GET /api/v1/activities/1
  → ActivityController.getActivity(1)            reads the HTTP request
  → ActivityService.getActivity(1)               transaction starts
  → ActivityRepository.findByIdAndActiveTrue(1)  → PostgreSQL SELECT
  ← Activity entity
  → ActivityResponse.from(activity)              entity → DTO, still inside the transaction
  ← transaction ends
  ← Jackson writes JSON → 200
```

---

## 13. Time zones: Dubai date to UTC range (A04)

Request: `GET /api/v1/activities/1/slots?date=2026-12-05`

### Step 1: what the customer sends
- **Only a date**: `2026-12-05`. No time, no zone.
- The customer means: "the Trampoline Park slots on 5 December **in Dubai**."
- In the controller:
  ```java
  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date   // "2026-12-05" → LocalDate 2026-12-05
  ```
  - `@RequestParam` is required by default: missing `?date` → 400.
  - Wrong text, for example `?date=05-12-2026` or `abc` → 400.

### Step 2: what the database stores
- `slots.starts_at` is `TIMESTAMPTZ`. PostgreSQL always **stores UTC**.
- Dubai is UTC + 4. To get UTC from Dubai time, subtract 4 hours.
- The seed converts with `AT TIME ZONE`:
  ```sql
  ('2026-12-05' + time '10:00') AT TIME ZONE 'Asia/Dubai'   -- 10:00 Dubai → stored as 2026-12-05 06:00 UTC
  ```

| Dubai time (what the customer means) | UTC (what `starts_at` holds) |
| --- | --- |
| 2026-12-05 10:00 | 2026-12-05 06:00 |
| 2026-12-05 12:00 | 2026-12-05 08:00 |
| 2026-12-05 14:00 | 2026-12-05 10:00 |
| 2026-12-05 16:00 | 2026-12-05 12:00 |
| 2026-12-05 18:00 | 2026-12-05 14:00 |

- `Z` at the end means UTC: `2026-12-05T06:00Z`. `+04:00` means Dubai time: `2026-12-05T10:00+04:00`.
- `06:00Z` and `10:00+04:00` are **the same moment**, written in two ways.

### Step 3: the Dubai day becomes a UTC range
- The Dubai day 5 December runs from 00:00 Dubai on the 5th to 00:00 Dubai on the 6th. Both edges are converted to UTC:
```
Dubai:  12-05 00:00 ..... 10:00  12:00  14:00  16:00  18:00 ..... 12-06 00:00
UTC:    12-04 20:00 ..... 06:00  08:00  10:00  12:00  14:00 ..... 12-05 20:00
        ↑ from                    (the 5 slots)                   ↑ to
```
- The Java lines in `ActivityService.getSlots`:
```java
ZoneId zone = appProperties.timezone();                          // Asia/Dubai
Instant from = date.atStartOfDay(zone).toInstant();              // 2026-12-04T20:00:00Z
Instant to   = date.plusDays(1).atStartOfDay(zone).toInstant();  // 2026-12-05T20:00:00Z
```
```
date                          LocalDate      2026-12-05
  .atStartOfDay(zone)         ZonedDateTime  2026-12-05T00:00+04:00[Asia/Dubai]   ← 00:00 in Dubai
  .toInstant()                Instant        2026-12-04T20:00:00Z                 ← same moment in UTC

date.plusDays(1)              LocalDate      2026-12-06                           ← next day
  .atStartOfDay(zone)         ZonedDateTime  2026-12-06T00:00+04:00[Asia/Dubai]
  .toInstant()                Instant        2026-12-05T20:00:00Z
```
- The repository method `findByActivityIdAndStartsAtGreaterThanEqualAndStartsAtLessThanOrderByStartsAtAsc(1, from, to)` runs:
```sql
SELECT * FROM slots
WHERE activity_id = 1
  AND starts_at >= '2026-12-04 20:00Z'   -- from
  AND starts_at <  '2026-12-05 20:00Z'   -- to
ORDER BY starts_at                       -- → the 5 slots in the table above
```
- **Half-open range** (`>=` from, `<` to): a slot at exactly 00:00 Dubai on the 6th has `starts_at == to`, so it is listed only under the 6th. Every moment belongs to exactly one day.
- **Why not `WHERE starts_at::date = '2026-12-05'`:**
  - it compares the **UTC** date. A Dubai slot at 01:00 on the 5th is 21:00Z on the 4th, so it would be listed under the wrong day;
  - a function on the column stops PostgreSQL from using the index `slots_activity_start_uq (activity_id, starts_at)`. The range uses it.

### Step 4: UTC back to Dubai time (`SlotResponse.from`)
```java
slot.getStartsAt().atZone(zone).toOffsetDateTime()
```
```
slot.getStartsAt()            Instant         2026-12-05T06:00:00Z                ← from the DB
  .atZone(zone)               ZonedDateTime   2026-12-05T10:00+04:00[Asia/Dubai]  ← Java adds 4 hours
  .toOffsetDateTime()         OffsetDateTime  2026-12-05T10:00+04:00              ← drops the zone name
```
- JSON: `"startsAt": "2026-12-05T10:00:00+04:00"`. The same is done for `endsAt` (`07:00Z` → `11:00+04:00`).
- `OffsetDateTime` gives the standard ISO form with `+04:00`, without the `[Asia/Dubai]` part. Any client can read it.

### Why the activity is checked first
- `getSlots` first calls `findActiveActivity(id)`.
- Without it, `/activities/999/slots?date=...` would return `[]` with 200. The client could not tell "no slots that day" apart from "no such activity". With it → 404 `NOT_FOUND`.

### Java time types used (all from Java itself, `java.time`; no dependency)
| Type | Holds | Example |
| --- | --- | --- |
| `LocalDate` | Date only | `2026-12-05` |
| `ZoneId` | Zone rules | `Asia/Dubai` (from `app.timezone`) |
| `Instant` | One moment in UTC | `2026-12-05T06:00:00Z` (`Slot.startsAt`) |
| `ZonedDateTime` | Moment + zone | `2026-12-05T10:00+04:00[Asia/Dubai]` |
| `OffsetDateTime` | Moment + offset | `2026-12-05T10:00+04:00` (`SlotResponse.startsAt`) |

### Summary
```
"2026-12-05" (URL text)
  → LocalDate        2026-12-05                       controller
  → Instant from/to  2026-12-04T20:00Z / 12-05T20:00Z service
  → SQL → 5 Slot     startsAt 06:00Z ... 14:00Z       repository
  → OffsetDateTime   10:00+04:00 ... 18:00+04:00      SlotResponse
  → JSON
```

---

## 14. Error handling

### The error JSON (CLAUDE.md §9)
```json
{
  "errorCode": "NOT_FOUND",
  "message": "Activity 999 not found.",
  "traceId": "b7e3c1a9f2d84e10",
  "details": []
}
```
- `traceId` was `null` at the end of Part 1c. It has a value since Part 1d (section "Request tracing").

### Why we need it
- Without 1c, Spring Boot's default error JSON had no `errorCode`, and different errors had different shapes:
  ```json
  {"timestamp":"2026-11-30T10:00:00Z","status":404,"error":"Not Found","path":"/api/v1/activities/999"}
  ```

### What "throw" means
- When Java code finds a problem, it **throws an exception**: an object that says "something went wrong", with a message.
- The method **stops at once**. The lines after the `throw` do not run.
```java
Activity activity = activityRepository.findByIdAndActiveTrue(999)        // nothing found
        .orElseThrow(() -> new ApiException(NOT_FOUND, "NOT_FOUND", "Activity 999 not found."));  // THROW
return ActivityResponse.from(activity);                                   // never runs for 999
```

### How a thrown exception travels
- `throw` sends the exception object to the method that **called** this method. It goes back up the call chain until some code catches it.

| Who | Catches it? | What happens |
| --- | --- | --- |
| `ActivityService` | No | The method stops. The exception goes up to the controller |
| `ActivityController` | No (no try/catch) | The method stops. The exception goes up to Spring MVC |
| Spring MVC | **Yes** | It looks for an `@ExceptionHandler` for this type → `GlobalExceptionHandler` |

```
ActivityService        → throws ApiException(404, "NOT_FOUND", "Activity 999 not found.")
ActivityController     → does not handle it, passes it up
Spring                 → "who handles ApiException?" → GlobalExceptionHandler.handleApiException
GlobalExceptionHandler → build(...) → ResponseEntity(404, ApiErrorResponse)
Client                 ← 404 + {"errorCode":"NOT_FOUND", ...}
```
- **The service says what went wrong (throws). `GlobalExceptionHandler` is the only place that builds error JSON.**

### ApiException
- `src/main/java/com/leisurebook/common/ApiException.java`. Services throw it for expected errors.
- Holds the 3 things the JSON needs:

| Code | What it does | Value for activity 999 |
| --- | --- | --- |
| `private final HttpStatus status` | Field for the HTTP status | `HttpStatus.NOT_FOUND` (404) |
| `private final String errorCode` | Field for the code in the JSON | `"NOT_FOUND"` |
| `super(message)` | Gives the message to `RuntimeException`, which already has a field and `getMessage()` for it | `"Activity 999 not found."` |
| `@Getter` | Lombok writes `getStatus()` and `getErrorCode()` | |

- **Why `RuntimeException`, not `Exception`:** with a plain `Exception`, Java forces every method in the chain (service, controller) to add `throws ApiException`. A `RuntimeException` passes up the chain with no extra code.
- In Step 2: `@Transactional` **rolls back** when a `RuntimeException` leaves the method. So when one slot is full, the `ApiException` also undoes the spots already held for the other slots (rule R3).
- **Import:** `org.springframework.http.HttpStatus`, from `spring-boot-starter-webmvc`. `RuntimeException`, from Java itself.

### ApiErrorResponse
- `src/main/java/com/leisurebook/common/ApiErrorResponse.java`: a record = the **shape** of the error JSON. Each field becomes one JSON field.
```java
public record ApiErrorResponse(String errorCode, String message, String traceId, List<Detail> details) {
    public record Detail(String field, String message) { }   // which field is wrong, e.g. {"field":"date", ...}
}
```

### GlobalExceptionHandler
- **Import:** `org.springframework.web.bind.annotation.RestControllerAdvice` and `ExceptionHandler`, from `spring-boot-starter-webmvc`.
- `@RestControllerAdvice`: "if any controller throws an exception, come to this class". One class for the whole app.
- `@ExceptionHandler(X.class)`: "this method handles exception `X`". Spring passes the exception in as `ex`.
```java
@ExceptionHandler(ApiException.class)
public ResponseEntity<ApiErrorResponse> handleApiException(ApiException ex) {
    return build(ex.getStatus(), ex.getErrorCode(), ex.getMessage(), List.of());   // 404, "NOT_FOUND", message, no details
}

private ResponseEntity<ApiErrorResponse> build(HttpStatus status, String errorCode, String message, List<Detail> details) {
    String traceId = MDC.get(TraceIdFilter.MDC_KEY);
    return ResponseEntity.status(status).body(new ApiErrorResponse(errorCode, message, traceId, details));
}
```
- `ResponseEntity` (import `org.springframework.http.ResponseEntity`, from `spring-web` inside `spring-boot-starter-webmvc`): the full HTTP answer = **status** + **body**.
  - **Why here but not in `ActivityController`:** a controller that returns a plain record always gets 200. Errors need 404, 400, 500 and others, so the handler sets the status itself.
- `build(...)` is the **only** method that creates an error response. Every handler calls it, so every error has the same 4 fields.
```
build(404, "NOT_FOUND", "Activity 999 not found.", [])
  MDC.get(TraceIdFilter.MDC_KEY)   → "b7e3c1a9f2d84e10"
  new ApiErrorResponse(...)        → the record with the 4 fields
  ResponseEntity.status(404)       → the HTTP status
    .body(record)                  → the body → Jackson → JSON
```

### Errors that Spring throws (before our controller runs)
- `/activities/abc`: Spring cannot turn `"abc"` into `Long id` → throws `MethodArgumentTypeMismatchException` (import `org.springframework.web.method.annotation.MethodArgumentTypeMismatchException`). Our controller is never called.
  - `ex.getName()` = the parameter name (`"id"`), `ex.getRequiredType()` = `Long` → `details: [{"field":"id","message":"must be a valid Long"}]`.
  - Same for `?date=02-12-2026` → `field: "date"`, `must be a valid LocalDate`.
- Unknown URL, wrong HTTP method, missing `?date`: Spring's exception implements `ErrorResponse` (import `org.springframework.web.ErrorResponse`) and **already carries the status**.
  ```java
  if (ex instanceof ErrorResponse springError) {
      HttpStatus status = HttpStatus.valueOf(springError.getStatusCode().value());     // 404, 405, 400
      String errorCode = status == HttpStatus.BAD_REQUEST ? "VALIDATION_FAILED" : status.name();  // 405 → "METHOD_NOT_ALLOWED"
      return build(status, errorCode, ex.getMessage(), List.of());
  }
  ```

### How Spring picks the handler
- `@ExceptionHandler(Exception.class)` matches **every** exception (all extend `Exception`).
- Spring always picks the **most exact** match: `ApiException` → `handleApiException`; `MethodArgumentTypeMismatchException` → `handleTypeMismatch`; everything else → `handleOther` (Spring web errors and real bugs).

| Exception | Example | Result |
| --- | --- | --- |
| `ApiException` | `/activities/999` | 404 `NOT_FOUND` |
| `MethodArgumentTypeMismatchException` | `/activities/abc`, `?date=30-11-2026` | 400 `VALIDATION_FAILED` + `details` |
| `MethodArgumentNotValidException` | bad `@Valid` body (from Step 2) | 400 `VALIDATION_FAILED` + `details` |
| `HttpMessageNotReadableException` | body is not JSON (from Step 2) | 400 `VALIDATION_FAILED` |
| Spring web error (`ErrorResponse`) | unknown URL, `POST /activities`, missing `?date` | 404 / 405 / 400 |
| any other `Exception` | a real bug | 500 `INTERNAL_ERROR` + stack trace in the log |

### Why no stack trace for client errors
- A wrong URL or a bad date is the client's mistake, not a bug. Logging a stack trace for it only fills the log.
- For a real bug (500), we log the full stack trace but **never send it to the client**: it shows internal details.

### traceId in the error JSON
- `build(...)` reads it with `MDC.get(TraceIdFilter.MDC_KEY)`. See section "Request tracing" for where it comes from.

---

## 15. Request tracing: traceId, threads, MDC, filter

### What I see: logs
- Logs are the lines the app prints in the console, for example `INFO Tomcat started on port 8080`.
- Our logs go to the **console only**. There is no `logging.file.name` in `application.yaml`, so Spring Boot writes no file (its default).

### The problem
- Two requests at the same second print mixed lines:
  ```
  INFO  Creating order for user 1
  INFO  Creating order for user 2
  ERROR Slot 101 is full          ← whose request?
  ```

### The fix: one random code per request (the traceId)
```
INFO  [aaa111] Creating order for user 1
INFO  [bbb222] Creating order for user 2
ERROR [bbb222] Slot 101 is full   ← user 2 (Omar)
```

### Threads
- Tomcat (the web server inside `spring-boot-starter-webmvc`) runs each request on **one thread**, from start to end. A thread is a worker that runs our Java code.
- Two requests at the same time → two threads (`http-nio-8080-exec-1`, `exec-2`).
- Tomcat **reuses** threads: when a request ends, the same thread takes the next request.

### MDC
- **Import:** `org.slf4j.MDC`, from SLF4J (comes with Spring Boot logging).
- A small key → value map. **Each thread has its own.**
  ```java
  MDC.put("traceId", "aaa111");  // key "traceId" is fixed; the value is new for each request
  MDC.get("traceId");            // read it (GlobalExceptionHandler does this)
  MDC.remove("traceId");         // delete it from this thread
  ```
- The log pattern in `application.yaml` prints it on every line: `level: "%5p [%X{traceId:-}]"`. `%X{traceId}` reads it from the MDC of the current thread. `:-` prints nothing when it is missing (`[]`).

### The filter
- A filter is code that runs for **every request**: before the controller and again after it.
- `TraceIdFilter` (`src/main/java/com/leisurebook/common/TraceIdFilter.java`):
  - `extends OncePerRequestFilter` (import `org.springframework.web.filter.OncePerRequestFilter`, from `spring-web` inside `spring-boot-starter-webmvc`): Spring runs it one time per request. We write only `doFilterInternal`.
  - `@Component`: Spring creates it at start and **registers it for every URL automatically**.
  - `@Order(Ordered.HIGHEST_PRECEDENCE)`: it runs before every other filter.
```
Request (thread exec-1)
 → TraceIdFilter: get or create id, MDC.put, set X-Trace-Id header
 → chain.doFilter(...) → Controller → Service → GlobalExceptionHandler (if error)
 → TraceIdFilter (finally): log "GET /api/v1/activities/1 -> 200 (35 ms)", MDC.remove
 → Response
```

### Rules inside the filter
- **Reuse a client id only if it is safe:** letters, digits and `-`, up to 64 characters. An id with a line break could print fake lines into our log.
- **Set the header before `chain.doFilter`:** once the controller writes the body, headers can no longer change.
- **`MDC.remove` in `finally`:** runs even after an exception. Without it, the reused thread would print the old id for the next request.
- **Log before `MDC.remove`:** otherwise the request log line has no id.

### Why the `X-Trace-Id` header is needed
- A **header** is a `name: value` line sent with the response, separate from the JSON body.
- `GlobalExceptionHandler` runs **only on errors**. A 200 response has no `traceId` in its JSON.
- We do not add `traceId` to every DTO: it would mix technical data with business data.

| Response | `traceId` in JSON | `X-Trace-Id` header |
| --- | --- | --- |
| Error (404, 400, 500) | ✅ | ✅ |
| Success (200, 201) | ❌ | ✅ |

### The request log line
- Without it, a successful request wrote **no log line**, so its traceId could not be found anywhere.
```java
long start = System.nanoTime();                      // from Java itself
...
long ms = (System.nanoTime() - start) / 1_000_000;   // nanoseconds → milliseconds
log.info("{} {} -> {} ({} ms)", request.getMethod(), request.getRequestURI(), response.getStatus(), ms);
```
- `{}` is a place for a value. SLF4J fills them in order.
- **Import:** `org.slf4j.Logger`, `org.slf4j.LoggerFactory`, from SLF4J.
- Real output:
  ```
  INFO [9181fcf4f7bd4d42] ... [nio-8080-exec-2] TraceIdFilter : GET /api/v1/activities/999 -> 404 (538 ms)
  ```

---

## 16. Current user: @CurrentUser and the argument resolver

### The problem
- An order belongs to one user (`orders.user_id`). The server must know **who** sends `POST /orders` or `GET /me/orders` (rule R7: a user sees only their own orders).
- Login is out of scope. The client sends the header `X-User-Id: 1` (Sara) or `X-User-Id: 2` (Omar).

### The 3 checks → 401 UNAUTHORIZED
| Header | Result |
| --- | --- |
| `X-User-Id: 1` | ✅ `userId = 1` |
| *(missing)* | ❌ `Missing X-User-Id header.` |
| `abc` | ❌ `X-User-Id must be a number.` |
| `999` | ❌ `Unknown user 999.` |

### Where the check lives
- **Not in each controller method:** the same 6 lines would be copied into 5 methods (A05–A09). One forgotten copy = no check.
- **Not in a filter:**
  - a filter runs on **every URL**, so public `/activities` would get 401;
  - an exception thrown in a filter does **not** reach `GlobalExceptionHandler` (the filter runs before `DispatcherServlet`), so we would get Spring Boot's default 500 JSON.
  ```
  Tomcat
   └─ Filters (TraceIdFilter)                ← before Spring MVC
       └─ DispatcherServlet (Spring MVC)
           ├─ argument resolvers (@PathVariable, @CurrentUser)
           ├─ Controller → Service
           └─ GlobalExceptionHandler          ← catches errors only from inside this box
  ```
- **In an argument resolver:** written once, runs only for parameters marked `@CurrentUser`, and its `ApiException` reaches `GlobalExceptionHandler`.

### Annotation = a label
- Anything that starts with `@` is an annotation. It has **no logic**. Other code looks for it and does the work.
- `@PathVariable`: Spring wrote the label **and** the code that reads it.
- `@CurrentUser`: **we** wrote the label (`CurrentUser.java`) **and** the code that reads it (`CurrentUserArgumentResolver.java`).
```java
@Target(ElementType.PARAMETER)        // allowed only on a method parameter; anywhere else → compile error
@Retention(RetentionPolicy.RUNTIME)   // kept while the app runs, so the resolver can see it
public @interface CurrentUser { }     // @interface = declare a new annotation
```
- Retention choices: `SOURCE` (removed by the compiler), `CLASS` (Java's default, not readable at run time), `RUNTIME` (readable at run time). Without `RUNTIME`, the resolver never sees the label.
- **Import:** `java.lang.annotation.*`, from Java itself.

### The resolver (`CurrentUserArgumentResolver`)
- `implements HandlerMethodArgumentResolver` (import `org.springframework.web.method.support.HandlerMethodArgumentResolver`, from `spring-web` inside `spring-boot-starter-webmvc`). Two methods:
  - `supportsParameter(MethodParameter p)`: Spring asks for **each controller parameter** "is this yours?". Ours returns `p.hasParameterAnnotation(CurrentUser.class)`.
  - `resolveArgument(...)`: called only if the first returned `true`. **Its return value becomes the parameter's value.** It reads `webRequest.getHeader("X-User-Id")`, runs the 3 checks, returns `1`.
- `Long.parseLong("abc")` (Java) throws `NumberFormatException` → we catch it and throw 401.

### Registering it (`WebConfig`)
- `@Component` on the resolver only **creates** the object.
- Spring MVC uses only the resolvers in its list. `WebConfig implements WebMvcConfigurer` (import `org.springframework.web.servlet.config.annotation.WebMvcConfigurer`, from `spring-boot-starter-webmvc`) adds it:
  ```java
  @Override
  public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
      resolvers.add(currentUserArgumentResolver);   // Spring calls this once at start
  }
  ```
- `@Configuration`: a class that holds setup. **Spring does automatically:** it finds every `WebMvcConfigurer` bean and calls its methods at start.

### Checking the user exists (`UserService`)
- The resolver is in `common`; `UserRepository` is in `catalog`. CLAUDE.md §7: call another package's **service**, never its repository. So `UserService.exists(id)` is in `catalog`.
- `userRepository.existsById(id)`: a free method from `JpaRepository`. Sends a query like `SELECT count(*) FROM users WHERE id = ?` and returns `true`/`false`. It does not load the `User` row (`findById` would).

### The whole flow
```
App start:  WebConfig.addArgumentResolvers → our resolver joins Spring MVC's list

Request GET /api/v1/me/orders, X-User-Id: 1   (Step 2)
 → TraceIdFilter
 → DispatcherServlet finds myOrders(@CurrentUser Long userId)
 → supportsParameter → true
 → resolveArgument → "1" → 1 → UserService.exists(1) → UserRepository.existsById(1) → true
 → myOrders(1)
```

---

## 17. Tests so far

### How the tests connect to testdb
- `.env` holds two sets of values. Only the database name at the end differs:
  ```properties
  DB_URL=jdbc:postgresql://<neon-host>/neondb?sslmode=require        # dev
  TEST_DB_URL=jdbc:postgresql://<neon-host>/testdb?sslmode=require   # tests
  ```
- Two `application.yaml` files:
  | File | Used when | Database line |
  | --- | --- | --- |
  | `src/main/resources/application.yaml` | you run the app | `url: ${DB_URL}` |
  | `src/test/resources/application.yaml` | you run tests | `url: ${TEST_DB_URL}` |
- During `./mvnw test`, Maven puts the **test** folder first. Same file name → Spring uses **only** the test `application.yaml`.
- **Spring does automatically:** from `spring.datasource.*` it creates one **DataSource** (the object holding open connections; HikariCP pool). Flyway, Hibernate, repositories and `JdbcTemplate` all use it.
```
./mvnw test
 → Spring picks src/test/resources/application.yaml   (main one ignored)
 → reads .env → url = ${TEST_DB_URL} → .../testdb
 → DataSource → testdb
 → Flyway (clean + migrate), Hibernate, repositories, JdbcTemplate all use testdb
```
- Proof in the test log: `Database JDBC URL [jdbc:postgresql://...neon.tech/testdb?sslmode=require]`.

### How a test is written
```java
class ActivityControllerTest extends IntegrationTestBase {          // (1) app + mockMvc + reset from the parent

    @Test                                                            // (2) JUnit runs this method
    void getActivity_returnsTrampolinePark() throws Exception {      // (3) name = expected behaviour
        mockMvc.perform(get("/api/v1/activities/1"))                 // (4) send the request (like curl)
                .andExpect(status().isOk())                          // (5) check the status: 200
                .andExpect(jsonPath("$.name").value("Trampoline Park"));  // (6) check one JSON field
    }
}
```
- (4) `.param("date", "2026-12-02")` adds a query value; `.header("X-User-Id", "1")` adds a header.
- (5) Other status checks: `isNotFound()` (404), `isBadRequest()` (400), `isUnauthorized()` (401).
- (6) `jsonPath`: `$` = whole JSON, `$.name` = field `name`, `$[0].name` = `name` of the first list item, `$.length()` = number of list items.
- `get`, `status`, `jsonPath` are static imports from `org.springframework.test.web.servlet...` (`spring-test`, in `spring-boot-starter-webmvc-test`).
- A failing check prints what was different: `JSON path "$.name" expected:<Trampoline> but was:<Trampoline Park>`.
- Run: `./mvnw test` (all), `./mvnw test -Dtest=ActivityControllerTest` (one class), or ▶ in VS Code.

### contextLoads
- `src/test/java/com/leisurebook/LeisurebookApplicationTests.java`: one test, `contextLoads()`.
- `@SpringBootTest` (import `org.springframework.boot.test.context.SpringBootTest`) starts the whole app against `testdb`.
- The test passes only if: `.env` is read, Flyway runs V1 + seed, and `ddl-auto: validate` finds every entity matches its table.
- Spring Boot 4 brings **JUnit 6**, not JUnit 5. Tests are written the same way (`@Test` from `org.junit.jupiter.api`).
- Run all tests: `./mvnw test`.

### MockMvc (`CurrentUserArgumentResolverTest`)
- Sends a request **into Spring MVC without starting Tomcat**. The request still goes through our filters, `DispatcherServlet`, resolvers, controllers and `GlobalExceptionHandler`. The database is the real `testdb`.
- `@AutoConfigureMockMvc` (import `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`, from `spring-boot-starter-webmvc-test`; Boot 4 package) makes Spring Boot create a `MockMvc` object we get with `@Autowired`.
```java
mockMvc.perform(get("/test/current-user").header("X-User-Id", "999"))   // send the request
       .andExpect(status().isUnauthorized())                             // check 1: status 401
       .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));        // check 2: a JSON field ($ = top of the JSON)
```
- We use classic `MockMvc`, not the newer `MockMvcTester`, because it is the one seen most in jobs and interviews.

### A controller that exists only in the test
- No real endpoint used `@CurrentUser` yet, so `src/test/java/com/leisurebook/common/CurrentUserTestController.java` has `GET /test/current-user`.
- It is a **top-level class in `src/test/`**, so component scanning finds it in every test app. No `@Import` is needed. The real app (built from `src/main/`) never has this URL.
- First version: it was a nested class with `@Import(...)` on the test class. That made the test setup different from the other classes → a second app start (see "Context caching").
- Test names describe behaviour: `knownUser_isPassedToController`, `missingHeader_returns401`, `notANumber_returns401`, `unknownUser_returns401`.

### The problem: tests share one database
```
Test A: book 20 spots on slot 101    → available = 0   (left like this)
Test B: book 2 spots on slot 101     → 409 SLOT_FULL ❌  (expected 201)
```
- Test B's result depends on which test ran before it. A test must give the same result in any order.

### Fix 1: clean + migrate once, before all tests (`FlywayCleanMigrateConfig`)
- Normally Spring Boot calls `flyway.migrate()` by itself at start.
- A bean of type `FlywayMigrationStrategy` **replaces** that call. Spring Boot calls our lambda and passes in the `Flyway` object:
  ```java
  @Bean
  FlywayMigrationStrategy cleanThenMigrate() {
      return flyway -> {
          flyway.clean();    // delete every table and all data in testdb
          flyway.migrate();  // run V1 + seed again
      };
  }
  ```
- **Import:** `org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy`, from `spring-boot-starter-flyway` (Boot 4 package; Boot 3 had `...boot.autoconfigure.flyway`).
- `@TestConfiguration` (import `org.springframework.boot.test.context.TestConfiguration`): setup for tests only. Not picked up by itself; a test must `@Import` it.
- After clean + migrate, ids start again from 1, and the seed makes slots from today → tests can use activity 1 and "tomorrow".
- **Safety:** Flyway refuses `clean()` by default. Only `src/test/resources/application.yaml` has `spring.flyway.clean-disabled: false`. The clean code is only in `src/test/`.

### Context caching
- Starting the app takes ~30–60 s (Neon is far away).
- **Spring does automatically:** it keeps the started app and reuses it for every test class with **exactly the same setup** (same annotations, same `@Import`).
- A different setup → a second app start → clean + migrate again.
- Real run: `ActivityControllerTest` 80 s (started the app), `CurrentUserArgumentResolverTest` 2.4 s, `LeisurebookApplicationTests` 0.3 s (reused it).

### Fix 2: reset before each test (`IntegrationTestBase`)
```java
@SpringBootTest
@AutoConfigureMockMvc
@Import(FlywayCleanMigrateConfig.class)
public abstract class IntegrationTestBase {
    @Autowired protected MockMvc mockMvc;
    @Autowired protected JdbcTemplate jdbc;

    @BeforeEach
    void resetDatabase() {
        jdbc.execute("TRUNCATE order_status_history, order_items, orders RESTART IDENTITY CASCADE"); // Part 2e
        jdbc.update("UPDATE slots SET available = capacity");
    }
}
```
- `abstract`: no tests of its own; JUnit never runs it directly. `extends IntegrationTestBase`: the child gets the annotations, fields and `@BeforeEach`. `protected`: children can use the fields.
- `@BeforeEach` (import `org.junit.jupiter.api.BeforeEach`): runs before **each** `@Test`.
- `JdbcTemplate` (import `org.springframework.jdbc.core.JdbcTemplate`, from `spring-jdbc` inside `spring-boot-starter-data-jpa`): runs plain SQL. Spring Boot creates it automatically when a database is configured. Used because the SQL changes all 210 rows at once, and `TRUNCATE` is not a JPA operation.

### Catalog tests (`ActivityControllerTest`)
- 6 tests for A02–A04: list (3 activities), get activity 1, 404 for 999, tomorrow's 5 slots, bad date → 400, slots of 999 → 404.
- The date is **calculated**: `LocalDate.now(ZoneId.of("Asia/Dubai")).plusDays(1)`. A fixed date would stop working after 14 days.
- `jsonPath("$.length()")` = number of items in a JSON list. `$[0].name` = `name` of the first item.

### Part 2e lessons (2026-12-09): the full picture of tests

**A test = what I did by hand, written in Java.** Every test has 3 steps:
```
1. PREPARE → make the data you need     (e.g. slot 3 has only 1 free spot)
2. SEND    → mockMvc.perform(...)        (like curl)
3. CHECK   → andExpect(...) / assertThat (like reading with my eyes)
```
- Each `andExpect` line = one thing I would check with my eyes (status 404, `errorCode` = `NOT_FOUND`).

**Libraries (`pom.xml`)**
- Test starters have `<scope>test</scope>`: usable in `src/test/java`, not in `src/main/java`, not in the final app.
- Our 5 `...-test` starters all bring `spring-boot-starter-test`, which holds the real tools:

| Library | Gives |
| --- | --- |
| JUnit 6 | `@Test`, `@BeforeEach`; runs the test methods |
| Spring Boot Test | `@SpringBootTest`, `@TestConfiguration` |
| Spring Test (MockMvc) | `mockMvc.perform(...)`, `status()`, `jsonPath()` |
| JsonPath | reads one value from the JSON answer |
| AssertJ | `assertThat(x).isEqualTo(y)` for any Java value (e.g. a number read from the DB) |
| Mockito | fake objects (not used: our tests use the real DB) |

**Who runs the tests: Surefire**
- `./mvnw test` → Maven's **Surefire** plugin (added by the Spring Boot parent pom, not in our `pom.xml`) → finds test classes **by file name** → JUnit runs every `@Test` method.
- Names Surefire finds: `Test*`, `*Test`, `*Tests`, `*TestCase`. `OrderChecks.java` is **never run, and Maven shows no warning**.
- Surefire looks at the file name; JUnit looks at `@Test`; `@SpringBootTest` only starts the app.

**Safety of the test config**
- If `src/test/resources/application.yaml` is deleted, tests use the main file → `neondb`. Flyway `clean()` is then refused (`clean-disabled` is `true` by default) → all tests fail, dev data is safe.
- `${TEST_DB_URL}` has no default → missing value = Spring does not start. It never falls back to `DB_URL`.

**`TRUNCATE order_status_history, order_items, orders RESTART IDENTITY CASCADE`** (I wrote this line)
- `TRUNCATE`: empties the whole table at once (faster than `DELETE`, which goes row by row). The table stays.
- `RESTART IDENTITY`: the id counter starts again at 1 → every test sees the same ids.
- `CASCADE`: also empties tables that point to these tables (Step 4: `payments.order_id → orders`).
- Seed data (`users`, `activities`, `slots`) is **kept**: Flyway inserts it once, every test needs it. Only `slots.available` changes, and the `UPDATE` resets it.
- `jdbc.execute(sql)`: runs any SQL, returns nothing. `jdbc.update(sql)`: for INSERT/UPDATE/DELETE, returns the row count. TRUNCATE has no useful row count → `execute`.

**If a test class forgets `extends IntegrationTestBase`**
- `mockMvc` does not exist → **compile error**, so the whole `./mvnw test` fails. Also no `@SpringBootTest` (no app) and no reset.

**Order tests (`order/OrderControllerTest`, 3 tests)**
- Booking: 201, `total` 100.00, then **DB**: `available` 18, 1 order, 1 item, 1 history row.
- Rollback: 2nd slot set to `available = 0` → 409 `SLOT_FULL`, then **DB**: 1st slot still 20, 0 orders. The full slot must be the 2nd (items are sorted by id), or nothing is held before the error and the test proves nothing.
- 404: Sara's order → Sara gets 200, Omar gets 404 `NOT_FOUND` (R7).
- `jdbc.queryForObject(sql, Integer.class, args)` = one value; `jdbc.queryForList(sql, Long.class, args)` = one column, many rows. `"""` text block + `.formatted(...)` builds the JSON body.

**Concurrency test (`order/OrderConcurrencyTest`)** (all from the JDK, `java.util.concurrent`)
```
PREPARE  slot available = 1
10 × pool.submit(task)   → 10 threads start, each waits at gate.await()
gate.countDown()         → all 10 call orderService.createOrder at the same moment
future.get()             → collect "CREATED" or the errorCode
CHECK    1 × CREATED, 9 × SLOT_FULL, available = 0, 1 order
```
- `ExecutorService` / `Executors.newFixedThreadPool(10)`: a group of 10 threads that run tasks. `try (...)` closes it and waits for the tasks (Java 19+).
- `Callable<String>`: a task that returns a value. `Future<String>`: the "result later"; `get(60, SECONDS)` waits for it, and re-throws any unexpected exception, so the test fails.
- `CountDownLatch(1)`: a start gate. `await()` blocks; one `countDown()` opens it for all.
- It calls `OrderService` directly, not MockMvc: the race is in the service + database. `@Autowired private OrderService` in the test does not change the setup, so the app is still reused.
- Why only one wins: `tryHold` runs `UPDATE slots SET available = available - :qty WHERE id = :slotId AND available >= :qty AND starts_at > now()`. The first UPDATE locks the row; the others wait, then re-check the WHERE, find 0, change 0 rows → 409.

**Anchors**
- A test must never depend on what another test left in the database.
- Name every test class `...Test`.
- `@SpringBootTest` starts the app once. Flyway rebuilds `testdb` once. `@BeforeEach` cleans orders before every test.

---

## 18. Stopping double booking: race, locks, rollback (Step 2 concepts)

### The race: check-then-act
- Slot 101 has `available = 1`. Sara and Omar each order 1 spot at the same moment. Tomcat runs each request on its own thread.
- Wrong code: `SELECT available` in Java → `if (available >= 1)` → `UPDATE ... SET available = 0`.
```
t1  A: SELECT → 1
t2  B: SELECT → 1
t5  A: UPDATE available = 0, COMMIT  → 201
t6  B: UPDATE available = 0, COMMIT  → 201   ← 2 orders, 1 spot (lost update)
```
- `slots_available_ck` does not catch it: both write `0`, which is allowed. The CHECK is only the safety net.

### The fix: the check inside one UPDATE
```sql
UPDATE slots SET available = available - 1
WHERE id = 101 AND available >= 1 AND starts_at > now();   -- returns 1 (held) or 0 (not held)
```
- An `UPDATE` puts a **row lock** on the row until `COMMIT` or `ROLLBACK`. A second `UPDATE` on the same row **waits**. A plain `SELECT` does not wait.
- When the wait ends, PostgreSQL (default level `READ COMMITTED`) **reads the newest committed row again and checks the `WHERE` again**: `0 >= 1` is false → 0 rows → 409 `SLOT_FULL`.
- `available - 1` is calculated from the row at write time, not from an old value read by Java.

### Why `synchronized` fails
- It is a lock in the memory of **one JVM**. With 2 app instances there are 2 locks; only the database is shared.
- Even with 1 instance: `synchronized` is released when **your method returns**, but the Spring proxy runs `COMMIT` **after** that:
```
proxy: BEGIN → your method (synchronized) → method returns, lock released → GAP → proxy: COMMIT
```
- In the gap, thread B enters and still reads the old committed value `1`.
- It also blocks orders for **all** slots; the row lock blocks only the same slot.

### `SELECT ... FOR UPDATE`
- Reads the row and locks it. Then Java checks, then `UPDATE`, then `COMMIT`. Also correct.
- Not used: 2 statements instead of 1, the lock is held while Java runs, and if someone forgets `FOR UPDATE` the race comes back with no error.
- Better when Java must read many values and decide something complex before writing.

### Deadlocks and sorted slot IDs
- Sara locks 102 then wants 101; Omar locks 101 then wants 102 → each waits for the other → **deadlock**.
- PostgreSQL finds it after `deadlock_timeout` (default 1 second) and cancels one transaction: error `40P01 deadlock detected`.
- Fix: sort the items by `slotId` before holding. Everyone locks 101 before 102 → one waits, no cycle.

### Rollback undoes holds that worked (rule R3)
```
proxy: BEGIN
  tryHold(101, 2) → 1 row  → 20 → 18 (not committed)
  tryHold(102, 3) → 0 rows → throw ApiException SLOT_FULL
proxy: ROLLBACK → 101 back to 20 → GlobalExceptionHandler → 409
```
- Spring rolls back on `RuntimeException` and `Error` (`DefaultTransactionAttribute.rollbackOn()`). Checked exceptions commit unless `rollbackFor` is set.
- `ApiException` and `DataIntegrityViolationException` are `RuntimeException`s → rollback.
- Trap: if the method catches the exception and does not throw it again, the proxy commits.

---

## 19. Order entities (Part 2a)

### Files (package `com.leisurebook.order`)
| File | Table | Notes |
| --- | --- | --- |
| `OrderStatus.java` | values in `orders.status` | 5 values, same text as `orders_status_ck` |
| `Order.java` | `orders` | `@Version`, `@OneToMany items`, `addItem()` keeps `total` |
| `OrderItem.java` | `order_items` | `@ManyToOne` to `Order` and `Slot`; calculates `lineTotal` |
| `OrderStatusHistory.java` | `order_status_history` | insert only; `fromStatus` null for the first row |
| `OrderRepository.java`, `OrderStatusHistoryRepository.java` | | no `OrderItemRepository`: items are saved through the order (cascade) |

### `@Enumerated(EnumType.STRING)`
- **Import:** `jakarta.persistence.Enumerated` and `jakarta.persistence.EnumType`, from `spring-boot-starter-data-jpa`.
- Saves the enum **name** (`'PENDING_PAYMENT'`). The default `ORDINAL` saves the position (`0`), which breaks if someone reorders the enum.

### `@Version`
- **Import:** `jakarta.persistence.Version`, from `spring-boot-starter-data-jpa`.
- Insert writes `version = 0`. Every update by Hibernate is `UPDATE orders SET ..., version = 1 WHERE id = ? AND version = 0`.
- 0 rows changed → someone else changed the row first → Hibernate throws an optimistic locking exception. Used in Step 3.

### `@OneToMany(mappedBy = "order", cascade = CascadeType.ALL)`
- **Import:** `jakarta.persistence.OneToMany`, `jakarta.persistence.CascadeType`, from `spring-boot-starter-data-jpa`.
- `mappedBy = "order"`: the foreign key `order_items.order_id` belongs to the field `OrderItem.order`. The list in `Order` has no column of its own.
- `cascade = ALL`: `orderRepository.save(order)` also inserts every item in `order.items`.
```
save(order) → INSERT orders (gets id 1) → INSERT order_items (order_id = 1) for each item
```
- `addItem(item)` sets **both sides**: `item.order = this` (so `order_id` is written) and `items.add(item)` (so the list is right in memory). It also adds `lineTotal` to `total` (R6).

### `@CreationTimestamp` / `@UpdateTimestamp`
- **Import:** `org.hibernate.annotations.CreationTimestamp` / `UpdateTimestamp`, from `hibernate-core` inside `spring-boot-starter-data-jpa`.
- Hibernate fills the field with the current time on INSERT (both) and on every UPDATE (`@UpdateTimestamp` only).
- Needed because `DEFAULT now()` works only on INSERT, so `updated_at` would never change.
- `User.createdAt` uses the other way (`insertable = false`, database default) because we never write users.

### `userId` is a plain `Long`, not `@ManyToOne User`
- The order flow only needs the id, which comes from `X-User-Id`. No join to `users` is needed. The foreign key `orders_user_fk` still protects the data.

### How Hibernate checks the entities
- `ddl-auto: validate`: at startup Hibernate compares every entity field with the real column (name and type). A wrong name or type → the app does not start.
- Field `expiresAt` → column `expires_at`: Spring Boot's naming rule (camelCase → snake_case), no `@Column` needed.

---

## 20. Atomic hold: tryHold and release (Part 2b)

### Files
- `catalog/SlotRepository.java`: `tryHold` and `release`, native SQL.
- `catalog/SlotService.java` (new): `OrderService` calls this, never `SlotRepository` (CLAUDE.md §7).

### tryHold
```sql
UPDATE slots SET available = available - :qty
WHERE id = :slotId AND available >= :qty AND starts_at > now()
```
- Check + write in one statement, protected by the row lock (§18).
- Returns the **number of rows changed**: `1` = held, `0` = not held. It is the only way Java knows the result; no exception is thrown when 0.
- `0` has 3 possible reasons (no slot, already started, not enough spots). Part 2c reads the slot to find which one.

### New annotations
- `@Query(value = "...", nativeQuery = true)`: **Import:** `org.springframework.data.jpa.repository.Query`, from `spring-boot-starter-data-jpa`. Runs this exact SQL instead of a derived query.
- `@Modifying`: **Import:** `org.springframework.data.jpa.repository.Modifying`, same starter. Says the query changes data, so Spring runs it as an update and returns the row count (`int`). Without it Spring expects a SELECT and fails.
- `@Param("qty")`: **Import:** `org.springframework.data.repository.query.Param`, same starter. Binds the Java argument to `:qty` in the SQL.

### @Transactional on SlotService
- A `@Modifying` query must run inside a transaction.
- Called from `OrderService` (already in a transaction), it **joins** that transaction (default propagation `REQUIRED`). So a later failure in `OrderService` rolls the hold back too.

### Why native SQL and not dirty checking
- `slot.setAvailable(slot.getAvailable() - 3)` = read in Java, then write = the check-then-act race (§18).

---

## 21. Create an order: POST /api/v1/orders (Part 2c, A05)

### Files
| File | Job |
| --- | --- |
| `order/CreateOrderRequest.java` | request body record + `@NotNull`, `@Size(min = 1, max = 5)`, `@Valid` |
| `order/OrderController.java` | `@PostMapping`, `@ResponseStatus(CREATED)`, `@CurrentUser`, `@Valid @RequestBody` |
| `order/OrderService.java` | `createOrder`: the whole flow in one `@Transactional` method |
| `order/OrderResponse.java` | response record, built inside the transaction (LAZY slot and activity) |
| `catalog/SlotService.java` | new `getSlot` (404) |
| `common/GlobalExceptionHandler.java` | safety net: `DataIntegrityViolationException` with `slots_available_ck` → 409 `SLOT_FULL` |

### Flow
```
POST /api/v1/orders + X-User-Id: 1
 → TraceIdFilter → CurrentUserArgumentResolver (401) → @Valid on the body (400)
 → OrderController.createOrder → proxy BEGIN → OrderService.createOrder
     1. duplicate slotId → 400; sort items by slotId
     2. new Order(reference, userId, now + 15 min)
     3. for each item: getSlot (404) → quantity 1..max_per_booking (422) → tryHold (409 / 422) → addItem
     4. save(order) → INSERT orders + order_items; save(history NULL → PENDING_PAYMENT, "user:1")
     5. OrderResponse.from(order)
 → proxy COMMIT → 201 JSON
Any ApiException → proxy ROLLBACK → GlobalExceptionHandler → error JSON
```

### Which check gives which error
| Check | Where | Result |
| --- | --- | --- |
| no / bad `X-User-Id` | `CurrentUserArgumentResolver` | 401 `UNAUTHORIZED` |
| `items` empty or more than 5, `slotId` / `quantity` missing | `@Valid` annotations | 400 `VALIDATION_FAILED` + `details` |
| same `slotId` twice | `OrderService.sortedBySlotId` | 400 `VALIDATION_FAILED` |
| slot does not exist | `SlotService.getSlot` | 404 `NOT_FOUND` |
| quantity outside 1..max | `OrderService.checkQuantity` | 422 `QUANTITY_INVALID` |
| `tryHold` = 0 and slot started | `OrderService.hold` | 422 `SLOT_NOT_BOOKABLE` |
| `tryHold` = 0 otherwise | `OrderService.hold` | 409 `SLOT_FULL` |

### Tried by hand on testdb (2026-12-08)
- Slot 3 × 3 (Trampoline, 50.00) + slot 73 × 2 (Escape Room, 120.00) → 201, `total 390.00`, `startsAt +04:00`, `expiresAt ...Z`.
- Slot 3 × 2 + full slot 73 × 1 → 409, and slot 3 stayed at 17 (rollback, R3).

### SecureRandom
- **Import:** `java.security.SecureRandom`, from Java itself. Random numbers that cannot be predicted.
- `java.util.Random` can be predicted from earlier values, so someone could guess the reference of another order.

### Java streams and `::` (first seen in Part 2c)
- A **stream** passes the values of a list through steps. Each step gives new values to the next. The last step gives the result. The original list is not changed. From Java itself (Java 8+), no import.
- `.map(x)`: change each value. `.distinct()`: drop repeats. `.sorted(rule)`: reorder. `.count()`: last step, a `long`. `.toList()`: last step, a new list (Java 16+).
- Lambda `item -> item.slotId()`: input on the left of `->`, result on the right.
- Method reference `CreateOrderRequest.Item::slotId`: the same as `item -> item.slotId()`. Class on the left of `::`, method name without `()` on the right. Only for one simple method call.
- `Comparator.comparing(Item::slotId)` (import `java.util.Comparator`): the rule "smaller slotId first".
```
[Item(73,2), Item(3,3)]
 .stream().map(Item::slotId)        → 73, 3
 .distinct().count()                → 2       (= 2 items → no duplicate)
 .stream().sorted(comparing(slotId)) → Item(3,3), Item(73,2)
 .toList()                          → [Item(3,3), Item(73,2)]
```

---

## 22. Read orders: A06 one order, A07 my orders (Part 2d)

### Files
| File | Change |
| --- | --- |
| `order/OrderRepository.java` | `findByReferenceAndUserId`, `findByUserIdOrderByCreatedAtDesc(userId, Pageable)` |
| `order/OrderService.java` | `getOrder` (404), `getMyOrders` (paged), both `readOnly = true` |
| `order/OrderController.java` | now `@RequestMapping("/api/v1")`: `/orders`, `/orders/{reference}`, `/me/orders` |
| `order/OrderSummaryResponse.java` | one row of "my orders": reference, status, total, createdAt (no items) |
| `common/PageResponse.java` | `content`, `page`, `size`, `totalElements`, `totalPages` |
| `common/GlobalExceptionHandler.java` | `HandlerMethodValidationException` (`@Min` / `@Max` failed) → 400 with `details` |

### IDOR, and why 404 and not 403 (rule R7)
- IDOR = Insecure Direct Object Reference: the server returns an object only because the caller knows its id or reference, without checking the owner.
- Fix: the owner is part of the query: `WHERE reference = ? AND user_id = ?`. Another user's order is simply not found.
- 404, not 403: a 403 says "this order exists, but it is not yours". That tells an attacker which references are real. 404 gives the same answer for "not yours" and "does not exist".

### Paging
- `PageRequest.of(page, size)` (import `org.springframework.data.domain.PageRequest`, from `spring-boot-starter-data-jpa`) → Spring Data adds `LIMIT size OFFSET page × size`, and runs a second `COUNT(*)` query for `totalElements`.
- `Page.map(OrderSummaryResponse::from)` changes each entity into a DTO and keeps the page numbers.
- `@Min(0) page`, `@Min(1) @Max(50) size` on `@RequestParam`: Spring MVC checks them automatically → `HandlerMethodValidationException` → 400.

### Tried by hand on testdb (2026-12-08)
- A06: user 1 own order → 200. User 2 asks for user 1's order → 404. Unknown reference → 404. No header → 401.
- A07: user 2 → 3 orders, newest first. `page=1&size=2` → 1 order, `totalPages 2`. `size=0`, `page=-1`, `size=99` → 400 with `details`.

---

## 23. The 11 endpoints of the project

| Group | Endpoints | Notes |
| --- | --- | --- |
| Built into Spring | A01 `GET /actuator/health` | From `spring-boot-starter-actuator`, which we added ourselves in `pom.xml` (base setup). No other starter brings it. No code. |
| Customer APIs (`/api/v1`) | A02–A04 catalog ✅, A05–A07 orders, A08 cancel, A09 payments | The real product APIs. |
| Payment simulation | A10 `/fake-gateway/pay/...`, A11 `/webhooks/fake-gateway` | A10 acts as the outside payment company. A11 receives its signed result. |

```
A09 create payment → A10 "pay" (success|fail) → A10 sends signed POST → A11 webhook → order PAID
```

---

## 24. Revision questions

<details><summary>1. What is the difference between a V file and an R file in Flyway?</summary>

A V file runs once, in version order, and must never be edited after it ran (the checksum check fails). An R file runs again every time its content (checksum) changes, after all V files.
</details>

<details><summary>2. Why does the database have <code>slots_available_ck</code> if Java also checks free spots?</summary>

Two requests can run at the same moment. Java checks can both pass. The CHECK constraint is the last guard: PostgreSQL refuses any row where <code>available</code> is below 0 or above <code>capacity</code>.
</details>

<details><summary>3. Why do we turn a Dubai date into a UTC range in <code>getSlots</code>?</summary>

<code>starts_at</code> is stored in UTC. The Dubai day 2026-12-05 is the UTC range [2026-12-04T20:00Z, 2026-12-05T20:00Z). Comparing the UTC date would put a Dubai slot at 01:00 under the wrong day, and a function on the column stops PostgreSQL from using the index on <code>(activity_id, starts_at)</code>.
</details>

<details><summary>4. What happens if you call <code>slot.getActivity().getName()</code> in the controller?</summary>

With <code>open-in-view: false</code> the transaction has ended, so the lazy proxy cannot load the activity. Hibernate throws <code>LazyInitializationException</code>.
</details>

<details><summary>5. Why should a controller never return an entity?</summary>

It exposes internal columns, Jackson may touch lazy fields (hidden SQL or exceptions), and any table change would change the API.
</details>

<details><summary>6. Why does a call from one method to another in the same class get no transaction?</summary>

The transaction is started by the Spring proxy. A call with <code>this.method()</code> goes to the real object directly and skips the proxy.
</details>

<details><summary>7. What does <code>@Validated</code> on <code>AppProperties</code> give us?</summary>

Spring checks the constraints (<code>@NotBlank</code>, <code>@Positive</code>) when the app starts. A wrong or missing config value stops the app at once.
</details>

<details><summary>8. What is the N+1 problem?</summary>

1 query loads N rows, then 1 more query runs for each row to load a related entity. Fix with <code>join fetch</code> or <code>@EntityGraph</code>.
</details>

<details><summary>9. Why no <code>@Setter</code> on <code>Slot</code>?</summary>

<code>available</code> must change only through a safe, atomic SQL <code>UPDATE</code> (Step 2), never by setting a value in Java and saving it.
</details>

<details><summary>10. Why does every log line of one request show the same traceId, without passing it to each method?</summary>

The filter saves it once in the MDC. The MDC belongs to the thread, and the whole request runs on that one thread. The log pattern <code>%X{traceId}</code> reads it from the current thread's MDC for every line.
</details>

<details><summary>11. Why is <code>MDC.remove</code> in a <code>finally</code> block?</summary>

Tomcat reuses threads. <code>finally</code> runs even after an exception, so the thread is always clean. Without it, the next request on that thread would print the old traceId.
</details>

<details><summary>12. Why do we need the <code>X-Trace-Id</code> header if the error JSON already has <code>traceId</code>?</summary>

<code>GlobalExceptionHandler</code> runs only on errors. A 200 response has no traceId in its body. The header is on every response.
</details>

<details><summary>13. Why do we not reuse any <code>X-Trace-Id</code> the client sends?</summary>

An id with a line break or other strange characters could write fake lines into our log. We reuse it only if it has letters, digits and <code>-</code>, up to 64 characters.
</details>

<details><summary>14. What does an annotation like <code>@CurrentUser</code> do by itself?</summary>

Nothing. It is only a label. <code>CurrentUserArgumentResolver</code> looks for it (<code>supportsParameter</code>) and fills the value (<code>resolveArgument</code>).
</details>

<details><summary>15. What breaks if <code>CurrentUser</code> has no <code>@Retention(RUNTIME)</code>?</summary>

Java's default is <code>CLASS</code>: the label is not readable while the app runs. <code>hasParameterAnnotation(CurrentUser.class)</code> returns false, so the parameter is never filled by our resolver.
</details>

<details><summary>16. Why check <code>X-User-Id</code> in an argument resolver and not in a filter?</summary>

A filter runs on every URL (public endpoints would get 401), and an exception thrown in a filter does not reach <code>GlobalExceptionHandler</code> (wrong status and wrong JSON). The resolver runs only for <code>@CurrentUser</code> parameters, inside Spring MVC.
</details>

<details><summary>17. The resolver has <code>@Component</code>. Why do we also need <code>WebConfig</code>?</summary>

<code>@Component</code> only creates the object. Spring MVC uses only resolvers in its list; <code>addArgumentResolvers</code> adds ours to that list.
</details>

<details><summary>18. Why does the resolver call <code>UserService</code> and not <code>UserRepository</code>?</summary>

The resolver is in <code>common</code>, the repository in <code>catalog</code>. CLAUDE.md §7: another package may call a service, never a repository.
</details>

<details><summary>19. What is MockMvc, and does it use the real database?</summary>

A Spring test tool that sends requests into Spring MVC without starting Tomcat. Filters, resolvers, controllers and the error handler all run. Yes, the database is the real <code>testdb</code>.
</details>

<details><summary>20. Why do tests need a database reset, and why two kinds (once and before each test)?</summary>

Tests share <code>testdb</code>; data left by one test changes the result of the next. Clean + migrate once gives tables that match the migration files (slow, ~10 s on Neon). Before each test we only undo what tests change (<code>UPDATE slots SET available = capacity</code>, later <code>TRUNCATE</code>), which is fast.
</details>

<details><summary>21. What does a <code>FlywayMigrationStrategy</code> bean change?</summary>

Spring Boot no longer calls <code>flyway.migrate()</code> by itself. It calls our code instead, which runs <code>clean()</code> then <code>migrate()</code>.
</details>

<details><summary>22. What is context caching, and how can you break it by mistake?</summary>

Spring reuses one started app for all test classes with exactly the same setup. Adding a different annotation or <code>@Import</code> to one test class makes Spring start a second app (slow, and clean + migrate runs again).
</details>

<details><summary>23. Why does the slots test use <code>LocalDate.now(Dubai).plusDays(1)</code> and not a fixed date?</summary>

The seed creates slots for the next 14 days from today. A fixed date would have no slots after two weeks, and the test would fail with correct code.
</details>

<details><summary>24. What is a bean, and how long does it live compared with an entity?</summary>

A bean is an object Spring creates at startup (for example <code>ActivityService</code>). There is one per class, shared by all requests, until the app stops. An entity (<code>Activity</code>) is created by Hibernate for each query and lives only while the request uses it.
</details>

<details><summary>25. When does the lambda inside <code>orElseThrow(() -&gt; new ApiException(...))</code> run?</summary>

Only when the <code>Optional</code> is empty. For activity 1 it never runs and <code>orElseThrow</code> returns the <code>Activity</code>. For 999 it creates the exception, and <code>orElseThrow</code> throws it.
</details>

<details><summary>26. Why does <code>ApiException</code> extend <code>RuntimeException</code> and not <code>Exception</code>?</summary>

With <code>Exception</code>, Java forces every method in the chain to declare <code>throws ApiException</code>. A <code>RuntimeException</code> passes up through the service and the controller with no extra code. Also, <code>@Transactional</code> rolls back on a <code>RuntimeException</code> (needed in Step 2).
</details>

<details><summary>27. Why does <code>GlobalExceptionHandler</code> return <code>ResponseEntity</code>, but <code>ActivityController</code> returns a plain record?</summary>

A plain record always gives status 200. An error needs 404, 400, 500 and others. <code>ResponseEntity</code> holds both the status and the body.
</details>

<details><summary>28. Why does A04 check the activity before it loads the slots?</summary>

Without the check, an unknown activity returns <code>[]</code> with 200, the same as "no slots that day". With the check it returns 404 <code>NOT_FOUND</code>.
</details>

<details><summary>29. Why does <code>SlotResponse</code> use <code>OffsetDateTime</code> and not <code>Instant</code>?</summary>

<code>Instant</code> is always UTC (<code>06:00Z</code>). The API shows slot times in venue time (CLAUDE.md §8). <code>OffsetDateTime</code> gives <code>2026-12-05T10:00:00+04:00</code>: the Dubai time and the offset, in standard ISO form.
</details>

<details><summary>30. Why can two requests both book the last spot with SELECT then UPDATE?</summary>

Both SELECTs run before either UPDATE commits, so both read <code>available = 1</code> and both pass the Java check. Both then write 0. The CHECK constraint allows 0, so nothing fails.
</details>

<details><summary>31. Why does <code>UPDATE ... WHERE available &gt;= :qty</code> stop it?</summary>

The first UPDATE locks the row. The second waits until COMMIT, then PostgreSQL reads the new row and checks the WHERE again. It finds 0, changes 0 rows, and the code returns 409.
</details>

<details><summary>32. Why does <code>synchronized</code> not protect the slot?</summary>

Its lock lives in one JVM, so 2 app instances have 2 locks. Also it is released when the method returns, before the proxy commits.
</details>

<details><summary>33. Why do we sort slot IDs before holding them?</summary>

So every transaction locks rows in the same order. Then one waits for the other but no cycle forms, so there is no deadlock (<code>40P01</code>).
</details>

<details><summary>34. Why is there no <code>OrderItemRepository</code>?</summary>

<code>Order.items</code> has <code>cascade = ALL</code>, so saving the order also inserts its items.
</details>

<details><summary>35. Why does <code>tryHold</code> return an <code>int</code>?</summary>

It is the number of rows the UPDATE changed. 1 means the spots are held. 0 means the WHERE did not match (no slot, already started, or not enough spots). No exception is thrown, so the number is the only signal.
</details>

<details><summary>36. Why does another user's order return 404 and not 403?</summary>

403 would say the order exists. That lets an attacker find real references. 404 gives the same answer for not yours and does not exist (R7).
</details>

<details><summary>37. How does the code stop user 2 from reading user 1's order?</summary>

The owner is in the query: <code>findByReferenceAndUserId(reference, userId)</code>, so the SQL is <code>WHERE reference = ? AND user_id = ?</code>. There is no separate check that could be forgotten.
</details>

<details><summary>38. Why does A07 return a summary without items?</summary>

Loading the items, slots and activities of 10 orders would run many extra queries (N+1). The list needs only reference, status, total and date.
</details>

<details><summary>39. What are the 3 steps of every test?</summary>

PREPARE the data (for example slot 3 with 1 free spot), SEND the request (<code>mockMvc.perform</code>), CHECK the result (<code>andExpect</code>, <code>assertThat</code>).
</details>

<details><summary>40. You name a test class <code>OrderChecks.java</code>. Does <code>./mvnw test</code> run it?</summary>

No. Surefire finds test classes by file name only (<code>Test*</code>, <code>*Test</code>, <code>*Tests</code>, <code>*TestCase</code>). Maven prints BUILD SUCCESS and the test never runs.
</details>

<details><summary>41. What does <code>&lt;scope&gt;test&lt;/scope&gt;</code> mean in <code>pom.xml</code>?</summary>

The library can be used in <code>src/test/java</code> only. It cannot be used in <code>src/main/java</code> and is not put in the final app.
</details>

<details><summary>42. Why do we <code>TRUNCATE</code> the order tables but keep <code>users</code> and <code>slots</code>?</summary>

Orders are created by tests, so they must be removed before each test. Users and slots are seed data that Flyway inserts once and every test needs; only <code>slots.available</code> changes, and <code>UPDATE slots SET available = capacity</code> resets it.
</details>

<details><summary>43. What do <code>RESTART IDENTITY</code> and <code>CASCADE</code> do?</summary>

<code>RESTART IDENTITY</code> sets the id counter back to 1, so every test sees the same ids. <code>CASCADE</code> also empties the tables that point to these tables (for example <code>payments</code> from Step 4).
</details>

<details><summary>44. 3 test classes, 11 tests, all extend <code>IntegrationTestBase</code>. How often do Flyway clean and <code>resetDatabase()</code> run?</summary>

Flyway clean + migrate: once (the app starts once and is reused: context caching). <code>resetDatabase()</code>: 11 times, once before each <code>@Test</code>.
</details>

<details><summary>45. Why does the rollback test check the database and not only the 409 response?</summary>

The JSON only says what the API answered. It cannot show if the first slot's hold was undone. Only <code>SELECT available</code> shows it (still 20).
</details>

<details><summary>46. In the rollback test, why must the full slot be the second one?</summary>

The service handles items sorted by slot id. If the full slot came first, nothing would be held before the error, so the test would pass even without a rollback.
</details>

<details><summary>47. In the concurrency test, what does the <code>CountDownLatch</code> do?</summary>

It is a start gate. All 10 threads wait at <code>gate.await()</code>. One <code>gate.countDown()</code> releases them at the same moment, so they really race for the slot.
</details>

<details><summary>48. 10 threads, 1 free spot. Which result proves there is no double booking?</summary>

Exactly 1 <code>CREATED</code> and 9 <code>SLOT_FULL</code>, <code>available = 0</code> (never -1 or less), and exactly 1 order with quantity 1.
</details>
