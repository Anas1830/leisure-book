# LeisureBook: progress log

Newest day at the bottom. Claude adds an entry at the end of each part, step or day of work.
Each day lists: **Built**, **Fixed**, **Learned**, **Open items**, **Next**.

---

## 2026-11-26: Base setup (done by me)

**Built**
- Spring Boot 4.2.0 project (Java 21), springdoc-openapi 3.2.1, Lombok.
- Two Neon databases. DB values in `.env` (in `.gitignore`), loaded by `application.yaml`.
- `V1__catalog_and_users.sql` (users, activities, slots) and `R__seed_dev_data.sql` (2 users, 3 activities, 210 slots). Written by Claude at my request.
- Commit `9d02cdf`.

---

## 2026-11-27: Setup review and fixes

**Fixed (by me, after Claude's review)**
- Moved `LeisurebookApplication` and its test from `com.leisurebook.leisurebook` to `com.leisurebook`, so Spring scans `com.leisurebook.catalog`, `.order` and the other packages.
- Renamed `claude.md` to `CLAUDE.md`.
- `pom.xml`: springdoc version moved to `<properties>` as `springdoc.version`.
- Created `src/test/resources/application.yaml` using `TEST_DB_URL` / `TEST_DB_USER` / `TEST_DB_PASSWORD`. Same file name as the main config, so it replaces it in tests.
- Created a separate test database `testdb`. Fixed `TEST_DB_USER` to `neondb_owner` (it was the database name by mistake).
- `contextLoads()` test passes against `testdb`. Flyway applied V1 + seed there.
- Commit `7f3425f`.

**Other**
- Step 1 Part 1 (`@ConfigurationProperties` records) was built, then reverted at my request. It will be redone in Part 1a.
- CLAUDE.md §2a (how to explain) added by me. "Format: compact but complete" block added by Claude at my request.

**Learned**
- Layers: controller (HTTP only) → service (business logic, `@Transactional`) → repository (database only).
- Entity (Hibernate maps it to a table row) vs DTO record (only the fields the API shows). Never return entities.
- `@Transactional`: Spring gives the controller a proxy; the proxy starts the transaction, calls the real method, then commits or rolls back in PostgreSQL. Repository methods have their own default transaction, so the service needs `@Transactional` to make the whole business action one transaction.
- Persistence context and dirty checking: Hibernate keeps a snapshot of loaded values and sends `UPDATE` itself at commit.
- `LazyInitializationException`: a lazy proxy touched after the transaction ended.

---

## 2026-11-30: Concepts before Part 1a

**Learned**
- `FetchType.LAZY`: the related entity is a proxy with only the id; the first getter runs the SQL. JPA default for `@ManyToOne` is EAGER, so we write LAZY.
- N+1 problem: 1 query for N rows, then 1 query per row. Fix with `join fetch` or `@EntityGraph`.
- `spring.jpa.open-in-view: false`: the EntityManager is open only during a transaction. Hidden SQL in the controller or in Jackson is not possible; touching an unloaded lazy field later throws `LazyInitializationException`.

**Open items (write into CLAUDE.md §12 at the end of Step 1)**
- Dev database is `neondb`, test database is `testdb` (CLAUDE.md says `leisurebook_dev` / `leisurebook_test`).
- Test config is `src/test/resources/application.yaml`, not `.yml` (CLAUDE.md §8 says `.yml`).
- Spring Boot 4 brings JUnit 6, not JUnit 5. Tests are written the same way.

- Lombok: `@Getter` only. No `@Setter` (`available` must change only through safe SQL). No `@Data` (its `toString`/`equals` read lazy fields).
- No `@OneToMany` from Activity to slots: it would load all 70 slots; a repository query loads only the 5 of one date.

**Built: Step 1, Part 1a**
- Entities `User`, `Activity`, `Slot` in `com.leisurebook.catalog` (`Slot.activity` is `@ManyToOne(fetch = LAZY)`).
- Empty repositories `UserRepository`, `ActivityRepository`, `SlotRepository`.
- `AppProperties` (`app.*`) and `PaymentProperties` (`payment.*`) records, filled by `@ConfigurationPropertiesScan`.
- `./mvnw test` passes: `ddl-auto: validate` confirmed the entities match the V1 tables in `testdb`.

**Built: Step 1, Part 1b**
- `ActivityController` → `ActivityService` → `ActivityRepository` / `SlotRepository`, with DTO records `ActivityResponse` and `SlotResponse`.
- A02 `GET /api/v1/activities` (active only), A03 `GET /api/v1/activities/{id}`, A04 `GET /api/v1/activities/{id}/slots?date=YYYY-MM-DD`.
- A04 turns the Dubai date into a UTC range `[date 00:00 Dubai, next day 00:00 Dubai)` and shows times as `+04:00`.
- Checked by hand on the dev DB: A04 for 2026-11-30 returns 5 slots, 10:00 to 18:00 `+04:00`. `/activities/999` returns 404 (Spring's default JSON for now).
- Temporary: 404 uses `ResponseStatusException`; Part 1c replaces it with `ApiException`.

**Learned**
- Dubai day ≠ UTC day: `date.atStartOfDay(zone).toInstant()` gives the UTC start (2026-11-30 Dubai = from 2026-11-29T20:00Z). Half-open range `>= from AND < to`.

**Built: Step 1, Part 1c**
- `ApiException(HttpStatus, errorCode, message)`, the `ApiErrorResponse` record, and `GlobalExceptionHandler` (`@RestControllerAdvice`).
- `ActivityService` now throws `ApiException(404, "NOT_FOUND", ...)` instead of `ResponseStatusException`.
- Checked by hand: `/activities/999` → 404 `NOT_FOUND`; `/activities/abc` and a bad `?date` → 400 `VALIDATION_FAILED` with `details`; missing `?date` → 400; unknown URL → 404; `POST /activities` → 405 `METHOD_NOT_ALLOWED`. No stack traces logged for these.
- `traceId` is `null` until Part 1d.

**Open items (add to the list above)**
- `METHOD_NOT_ALLOWED` (405) and other Spring web error codes come from the HTTP status name. They are not in the CLAUDE.md §9 table.

**Next**
- Step 1, Part 1d: traceId filter + MDC + `X-Trace-Id` header. Waiting for my OK.

---

## 2026-12-01: Step 1, Parts 1d, 1e and 1f

**Built**
- `TraceIdFilter` (`common`): a `OncePerRequestFilter` that runs first for every request. It reuses the client's `X-Trace-Id` if it is safe (letters, digits, `-`, up to 64 characters), or else creates a 16-hex-character id. It saves the id in the MDC, adds the `X-Trace-Id` response header, and removes the id from the MDC in `finally`.
- `GlobalExceptionHandler` reads the id with `TraceIdFilter.MDC_KEY`.
- `TraceIdFilter` also writes one INFO line per request: `GET /api/v1/activities/1 -> 200 (35 ms)`, with the traceId. Before this, a successful request wrote no log line, so its traceId could not be found.
- `docs/learning.md`: all learning so far, sorted by topic, with revision questions.
- Checked by hand: `/activities/999` → 404 with the same id in the header and in the JSON. A client id `my-test-123` is reused. An unsafe id (`bad id`) is replaced. 200 responses also get the header. `./mvnw test` passes.

**Learned**
- Each request runs on one Tomcat thread from start to end. Threads are reused.
- MDC: a key → value map per thread. `%X{traceId}` in the log pattern prints it on every line.
- A filter runs before the controller and again after it, for every request.

**Built: Step 1, Part 1e (current user)**
- `@CurrentUser` annotation (`common`): a label for a controller parameter. `@Target(PARAMETER)`, `@Retention(RUNTIME)`.
- `CurrentUserArgumentResolver` (`common`): reads `X-User-Id`. Missing, not a number, or unknown user → `ApiException(401, "UNAUTHORIZED")`.
- `UserService.exists(id)` (`catalog`): uses `existsById`. The resolver calls the service, never `UserRepository` (§7).
- `WebConfig` (`common`, `WebMvcConfigurer`): adds the resolver to Spring MVC's list in `addArgumentResolvers`.
- `CurrentUserArgumentResolverTest`: MockMvc + a test-only controller (`/test/current-user`). 4 cases: `1` → 200; missing, `abc`, `999` → 401. `./mvnw test`: 5 tests, all pass.

**Learned**
- Annotation = a label with no logic; other code reads it. `@Retention(RUNTIME)` is needed to read it while the app runs.
- Argument resolver: Spring calls `supportsParameter`, then `resolveArgument`; the return value becomes the parameter.
- Why not a filter for the user check: a filter runs on every URL (public endpoints would get 401), and its exceptions do not reach `GlobalExceptionHandler`.
- `@Component` creates the object; `WebMvcConfigurer.addArgumentResolvers` registers it with Spring MVC. Both are needed.
- MockMvc sends requests into Spring MVC (filters included) without Tomcat; the database is still the real `testdb`.

**Built: Step 1, Part 1f (test base + catalog tests)**
- Test config: `spring.flyway.clean-disabled: false` (test only).
- `FlywayCleanMigrateConfig` (`@TestConfiguration`): a `FlywayMigrationStrategy` bean that runs `clean()` then `migrate()` instead of Spring Boot's automatic `migrate()`.
- `IntegrationTestBase`: `@SpringBootTest` + `@AutoConfigureMockMvc` + `@Import(FlywayCleanMigrateConfig)`, gives `mockMvc` and `jdbc`; `@BeforeEach` runs `UPDATE slots SET available = capacity`.
- `CurrentUserTestController` moved to its own file in `src/test` (found by component scan), so every test class has the same setup.
- `ActivityControllerTest`: 6 tests for A02–A04 (list, get, 404, tomorrow's 5 slots in `+04:00`, bad date 400, unknown activity slots 404). The date is `LocalDate.now(Dubai).plusDays(1)`, never a fixed date.
- `./mvnw test`: 11 tests, all pass. The app started once for all 3 test classes (context caching).

**Learned**
- Tests share one database; leftover data makes a test's result depend on test order.
- `FlywayMigrationStrategy` replaces Spring Boot's automatic `migrate()`. `@TestConfiguration` is used only through `@Import`.
- Context caching: the same test setup = one started app. A different `@Import` = a second app.
- `@BeforeEach`, `JdbcTemplate` for plain SQL, an `abstract` base class.

**Step 1 done.**

**Next**
- Step 2: I write `V2__orders.sql` (`orders`, `order_items`, `order_status_history`); Claude reviews it. Then `POST /orders` with the atomic hold.
