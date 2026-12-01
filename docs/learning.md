# LeisureBook: my learning notes

Everything I have learned so far, grouped by topic, in simple English.
Each topic uses real code and values from this project.
Last updated: 2026-12-01 (end of Step 1, with the extra explanations of 1c and of the tests).

**Contents**

1. [Project layers](#1-project-layers)
2. [Flyway (database migrations)](#2-flyway-database-migrations)
3. [SQL I used in V1 and the seed](#3-sql-i-used-in-v1-and-the-seed)
4. [Time zones: TIMESTAMPTZ, Instant, Dubai time](#4-time-zones-timestamptz-instant-dubai-time)
5. [Configuration: application.yaml, .env, properties records](#5-configuration-applicationyaml-env-properties-records)
6. [JPA entities](#6-jpa-entities)
7. [Lombok](#7-lombok)
8. [LAZY loading, N+1, open-in-view](#8-lazy-loading-n1-open-in-view)
9. [Transactions and the persistence context](#9-transactions-and-the-persistence-context)
10. [Spring Data repositories](#10-spring-data-repositories)
11. [Entity vs DTO](#11-entity-vs-dto)
12. [Controllers](#12-controllers)
13. [Error handling](#13-error-handling)
14. [Request tracing: traceId, threads, MDC, filter](#14-request-tracing-traceid-threads-mdc-filter)
15. [Current user: @CurrentUser and the argument resolver](#15-current-user-currentuser-and-the-argument-resolver)
16. [Tests so far](#16-tests-so-far)
17. [The 11 endpoints of the project](#17-the-11-endpoints-of-the-project)
18. [Revision questions](#18-revision-questions)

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

## 2. Flyway (database migrations)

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

## 3. SQL I used in V1 and the seed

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

## 4. Time zones: TIMESTAMPTZ, Instant, Dubai time

### In PostgreSQL
- `TIMESTAMPTZ` always **stores UTC**. It shows the value in the session time zone when you read it.
- `AT TIME ZONE 'Asia/Dubai'` converts. In the seed:
  ```sql
  ('2026-11-30' + time '10:00') AT TIME ZONE 'Asia/Dubai'
  -- "10:00 local Dubai time" → stored as 2026-11-30 06:00 UTC (Dubai is UTC+4)
  ```

### In Java
- **`java.time.Instant`** (from Java itself): one exact moment in UTC. `Slot.startsAt` is an `Instant`.
- **`java.time.ZoneId`** (from Java itself): a time zone, for example `Asia/Dubai`. We read it from `app.timezone`.
- **`java.time.LocalDate`** (from Java itself): a date with no time and no zone, for example `2026-11-30`.

### Showing a slot in Dubai time (`SlotResponse.from`)
```java
slot.getStartsAt()          // Instant 2026-11-30T06:00:00Z
    .atZone(zone)           // ZonedDateTime 2026-11-30T10:00+04:00[Asia/Dubai]
    .toOffsetDateTime();    // OffsetDateTime 2026-11-30T10:00+04:00 → JSON "2026-11-30T10:00:00+04:00"
```
- We use `OffsetDateTime` in the response because it shows the `+04:00` offset without the `[Asia/Dubai]` part.

### A Dubai day is not a UTC day (`ActivityService.getSlots`)
```java
ZoneId zone = appProperties.timezone();                       // Asia/Dubai
Instant from = date.atStartOfDay(zone).toInstant();           // 2026-11-30 00:00 Dubai = 2026-11-29T20:00:00Z
Instant to   = date.plusDays(1).atStartOfDay(zone).toInstant(); // 2026-12-01 00:00 Dubai = 2026-11-30T20:00:00Z
```
- If we searched by the UTC day, we would get the wrong slots.
- **Half-open range** `starts_at >= from AND starts_at < to`: the start is included, the end is not. A slot at exactly midnight belongs to one day only.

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

## 8. LAZY loading, N+1, open-in-view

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

## 9. Transactions and the persistence context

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

## 10. Spring Data repositories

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

### Optional
- `findByIdAndActiveTrue` returns `Optional<Activity>`: it may be empty.
```java
activityRepository.findByIdAndActiveTrue(999)
    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Activity 999 not found."));
```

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

### Constructor injection
```java
public ActivityController(ActivityService activityService) {
    this.activityService = activityService;
}
```
- **Spring does automatically:** a class with one constructor gets its arguments from the beans Spring created. No `@Autowired` needed.
- The field is `final`, so it can never be null or changed.

---

## 13. Error handling

### The error JSON (CLAUDE.md §9)
```json
{
  "errorCode": "NOT_FOUND",
  "message": "Activity 999 not found.",
  "traceId": null,
  "details": []
}
```
- In real responses, `traceId` has a value, for example `"9181fcf4f7bd4d42"` (from Part 1d, section 14).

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
```
ActivityService        → throws ApiException(404, "NOT_FOUND", "Activity 999 not found.")
ActivityController     → does not handle it, passes it up
Spring                 → "who handles ApiException?" → GlobalExceptionHandler.handleApiException
GlobalExceptionHandler → build(...) → ResponseEntity(404, ApiErrorResponse)
Client                 ← 404 + {"errorCode":"NOT_FOUND", ...}
```
- **The service says what went wrong (throws). `GlobalExceptionHandler` is the only place that builds error JSON.**

### ApiException
- `src/main/java/com/leisurebook/common/ApiException.java`. Extends `RuntimeException`, so methods do not need `throws`.
- Holds the 3 things the JSON needs: HTTP status (404), `errorCode` (`"NOT_FOUND"`), message. Services throw it for expected errors.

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
- `ResponseEntity` (import `org.springframework.http.ResponseEntity`, from `spring-web`): the full HTTP answer = **status** + **body**.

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
- `build(...)` reads it with `MDC.get(TraceIdFilter.MDC_KEY)`. See section 14 for where it comes from.

---

## 14. Request tracing: traceId, threads, MDC, filter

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

## 15. Current user: @CurrentUser and the argument resolver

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

## 16. Tests so far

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
        jdbc.update("UPDATE slots SET available = capacity");   // Step 2: + TRUNCATE order tables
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

---

## 17. The 11 endpoints of the project

| Group | Endpoints | Notes |
| --- | --- | --- |
| Built into Spring | A01 `GET /actuator/health` | From `spring-boot-starter-actuator`, which we added ourselves in `pom.xml` (base setup). No other starter brings it. No code. |
| Customer APIs (`/api/v1`) | A02–A04 catalog ✅, A05–A07 orders, A08 cancel, A09 payments | The real product APIs. |
| Payment simulation | A10 `/fake-gateway/pay/...`, A11 `/webhooks/fake-gateway` | A10 acts as the outside payment company. A11 receives its signed result. |

```
A09 create payment → A10 "pay" (success|fail) → A10 sends signed POST → A11 webhook → order PAID
```

---

## 18. Revision questions

<details><summary>1. What is the difference between a V file and an R file in Flyway?</summary>

A V file runs once, in version order, and must never be edited after it ran (the checksum check fails). An R file runs again every time its content (checksum) changes, after all V files.
</details>

<details><summary>2. Why does the database have <code>slots_available_ck</code> if Java also checks free spots?</summary>

Two requests can run at the same moment. Java checks can both pass. The CHECK constraint is the last guard: PostgreSQL refuses any row where <code>available</code> is below 0 or above <code>capacity</code>.
</details>

<details><summary>3. Why do we turn a Dubai date into a UTC range in <code>getSlots</code>?</summary>

<code>starts_at</code> is stored in UTC. The Dubai day 2026-11-30 starts at 2026-11-29T20:00Z, not 2026-11-30T00:00Z. Searching by the UTC day would return the wrong slots.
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
