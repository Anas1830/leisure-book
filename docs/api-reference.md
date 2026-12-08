# LeisureBook: API reference

One short section per API: what it does, the request, the response, the rules, and the tables it uses.

- ✅ **Built**: works now. The examples are real.
- 🕓 **Planned**: the design from CLAUDE.md. Details may change while we build it.

---

## Common to all APIs

- **Base URL:** `http://localhost:8080`
- **Current user:** order and payment APIs need the header `X-User-Id: 1` (Sara) or `2` (Omar).
  - Missing, not a number, or an unknown user → `401 UNAUTHORIZED`.
- **Every response** has the header `X-Trace-Id`, the id of this request in the logs.
- **Every error** has the same shape:
  ```json
  { "errorCode": "NOT_FOUND", "message": "Activity 999 not found.", "traceId": "b7e3c1a9f2d84e10", "details": [] }
  ```
- **Times:** slot times are shown in Dubai time (`+04:00`). All other times are UTC (`Z`).
- **Money:** always calculated by the server. The client never sends a price.

---

## A01 `GET /actuator/health`: is the app up? ✅

- **Request:** no headers, no body.
- **Response:** `200`
  ```json
  { "status": "UP" }
  ```
- **Rules:** `DOWN` (`503`) if the app cannot reach the database.
- **Tables:** none. Spring Boot Actuator only tests the database connection.
- **Code:** none. It comes from `spring-boot-starter-actuator`.

---

## A02 `GET /api/v1/activities`: list activities ✅

- **Request:** no headers, no body.
- **Response:** `200`
  ```json
  [
    { "id": 1, "name": "Trampoline Park",    "price": 50.00,  "durationMinutes": 60, "maxPerBooking": 10 },
    { "id": 2, "name": "Escape Room",        "price": 120.00, "durationMinutes": 60, "maxPerBooking": 6 },
    { "id": 3, "name": "Kids Cooking Class", "price": 90.00,  "durationMinutes": 90, "maxPerBooking": 4 }
  ]
  ```
- **Rules:** only active activities, sorted by id.
- **Tables:**

| Table | Read / write | Basis |
|---|---|---|
| `activities` | Read | `WHERE active = true ORDER BY id` |

- **Errors:** none (an empty list if no activity is active).

---

## A03 `GET /api/v1/activities/{id}`: one activity ✅

- **Request:** `GET /api/v1/activities/1`. No body.
- **Response:** `200`
  ```json
  { "id": 1, "name": "Trampoline Park", "price": 50.00, "durationMinutes": 60, "maxPerBooking": 10 }
  ```
- **Rules:** an inactive activity is treated as not found.
- **Tables:**

| Table | Read / write | Basis |
|---|---|---|
| `activities` | Read | `WHERE id = 1 AND active = true` |

- **Errors:**
  - `404 NOT_FOUND`: no active activity with this id (`/activities/999`).
  - `400 VALIDATION_FAILED`: id is not a number (`/activities/abc`).

---

## A04 `GET /api/v1/activities/{id}/slots?date=YYYY-MM-DD`: slots of one day ✅

- **Request:** `GET /api/v1/activities/1/slots?date=2026-12-08`. The date is a **Dubai** date.
- **Response:** `200` (5 slots, 10:00 to 18:00 Dubai time)
  ```json
  [
    { "id": 101, "startsAt": "2026-12-08T10:00:00+04:00", "endsAt": "2026-12-08T11:00:00+04:00", "capacity": 20, "available": 20 },
    "... 12:00, 14:00, 16:00, 18:00"
  ]
  ```
  (`101` is an example id.)
- **Rules:**
  - The activity must exist and be active. It is checked first, so an unknown activity gives 404, not `[]`.
  - The Dubai date becomes a UTC range: `2026-12-08` → from `2026-12-07T20:00Z` to `2026-12-08T20:00Z`.
  - Slots that already started today are still listed. Booking them is refused in A05 (rule R1).
- **Tables:**

| Table | Read / write | Basis |
|---|---|---|
| `activities` | Read | `WHERE id = 1 AND active = true` |
| `slots` | Read | `WHERE activity_id = 1 AND starts_at >= from AND starts_at < to ORDER BY starts_at` |

- **Errors:**
  - `404 NOT_FOUND`: unknown or inactive activity.
  - `400 VALIDATION_FAILED`: `date` missing or not `YYYY-MM-DD`.

---

## A05 `POST /api/v1/orders`: create an order and hold the spots ✅

- **Headers:** `X-User-Id: 1`. From Step 4 also `Idempotency-Key: <unique text>`.
- **Request body:**
  ```json
  { "items": [ { "slotId": 101, "quantity": 2 } ] }
  ```
- **Response:** `201`
  ```json
  {
    "reference": "K7M2Q9XA4BZT",
    "status": "PENDING_PAYMENT",
    "total": 100.00,
    "currency": "AED",
    "expiresAt": "2026-12-07T10:15:00Z",
    "items": [
      { "slotId": 101, "activityName": "Trampoline Park", "startsAt": "2026-12-08T10:00:00+04:00",
        "quantity": 2, "unitPrice": 50.00, "lineTotal": 100.00 }
    ]
  }
  ```
- **Rules:**
  - 1 to 5 items, and no `slotId` twice (R2).
  - Each `quantity` is from 1 to the activity's `maxPerBooking` (R2).
  - The slot must start in the future and have enough free spots (R1).
  - **All or nothing:** if any slot fails, nothing is held and no order is created (R3).
  - The server calculates `lineTotal = unitPrice × quantity` and `total` = the sum (R6).
  - The customer has 15 minutes to pay: `expiresAt = now + app.order-pay-minutes` (R4).
  - The hold is one atomic update per slot, so two users can never take the last spot together.
- **Tables:**

| Table | Read / write | Basis |
|---|---|---|
| `slots` | **Update** | `SET available = available - 2 WHERE id = 101 AND available >= 2 AND starts_at > now()` |
| `activities` | Read | the slot's activity: `price` (copied as `unitPrice`), `maxPerBooking` |
| `orders` | Insert | 1 row, status `PENDING_PAYMENT` |
| `order_items` | Insert | 1 row per slot |
| `order_status_history` | Insert | `NULL → PENDING_PAYMENT`, `changed_by = 'user:1'` |
| `idempotency_keys` | Insert / read | from Step 4: `WHERE user_id = 1 AND idempotency_key = ?` |

- **Errors:**
  - `400 VALIDATION_FAILED`: empty list, more than 5 items, duplicate `slotId`, quantity below 1.
  - `404 NOT_FOUND`: unknown slot.
  - `409 SLOT_FULL`: not enough free spots.
  - `422 SLOT_NOT_BOOKABLE`: slot already started, or activity not active.
  - `422 QUANTITY_INVALID`: quantity above `maxPerBooking`.
  - From Step 4: `400 IDEMPOTENCY_KEY_MISSING`, `409 REQUEST_IN_PROGRESS`, `422 IDEMPOTENCY_KEY_REUSED`.

---

## A06 `GET /api/v1/orders/{reference}`: one order ✅

- **Headers:** `X-User-Id: 1`.
- **Request:** `GET /api/v1/orders/K7M2Q9XA4BZT`. No body.
- **Response:** `200`, same shape as the A05 response, with the current `status`.
- **Rules:**
  - A user sees only their own orders (R7).
  - Another user's order returns **404, not 403**. A 403 would tell the caller that the order exists.
- **Tables:**

| Table | Read / write | Basis |
|---|---|---|
| `orders` | Read | `WHERE reference = 'K7M2Q9XA4BZT' AND user_id = 1` |
| `order_items` | Read | `WHERE order_id = <that order>` |
| `slots`, `activities` | Read | for `startsAt` and `activityName` of each item |

- **Errors:** `404 NOT_FOUND`: no such order, or it belongs to another user.

---

## A07 `GET /api/v1/me/orders?page=0&size=10`: my orders ✅

- **Headers:** `X-User-Id: 1`.
- **Request:** no body. `page` starts at 0 (default 0). `size` from 1 to 50 (default 10).
- **Response:** `200`
  ```json
  {
    "content": [
      { "reference": "K7M2Q9XA4BZT", "status": "PENDING_PAYMENT", "total": 100.00, "createdAt": "2026-12-07T10:00:00Z" }
    ],
    "page": 0, "size": 10, "totalElements": 1, "totalPages": 1
  }
  ```
- **Rules:** only the current user's orders, newest first.
- **Tables:**

| Table | Read / write | Basis |
|---|---|---|
| `orders` | Read | `WHERE user_id = 1 ORDER BY created_at DESC LIMIT 10 OFFSET 0` (index `orders_user_idx`) |

- **Errors:** `400 VALIDATION_FAILED`: `page` below 0 or `size` out of range.

---

## A08 `POST /api/v1/orders/{reference}/cancel`: cancel an order 🕓 Step 3

- **Headers:** `X-User-Id: 1`.
- **Request:** `POST /api/v1/orders/K7M2Q9XA4BZT/cancel`. No body.
- **Response:** `200`, the order with `"status": "CANCELLED"`.
- **Rules:**
  - Only an order in `PENDING_PAYMENT` can be cancelled (state machine, CLAUDE.md §5).
  - The spots go back **in the same transaction** as the status change.
  - Spots are never given back twice, even if the expiry job runs at the same moment (R5).
  - Only the owner can cancel. Another user's order → 404 (R7).
- **Tables:**

| Table | Read / write | Basis |
|---|---|---|
| `orders` | Update | `SET status = 'CANCELLED' WHERE id = ? AND status = 'PENDING_PAYMENT'` (+ `version` check) |
| `order_items` | Read | the slots and quantities to give back |
| `slots` | Update | `SET available = available + 2 WHERE id = 101` |
| `order_status_history` | Insert | `PENDING_PAYMENT → CANCELLED`, `changed_by = 'user:1'` |

- **Errors:**
  - `404 NOT_FOUND`: no such order, or another user's order.
  - `409 INVALID_STATE_TRANSITION`: the order is `PAID`, `CANCELLED` or `PAYMENT_PROCESSING`.
  - `409 CONCURRENT_UPDATE`: another process changed the order at the same moment.
  - `410 ORDER_EXPIRED`: the pay time has passed.

---

## Expiry job (not an API) 🕓 Step 3

- **What:** runs on a schedule, about every minute. It expires unpaid orders and gives the spots back (R4).
- **Rules:**
  - Only one app instance runs it at a time (ShedLock).
  - Same safety as cancel: a conditional status update, so spots are never given back twice (R5).
- **Tables:**

| Table | Read / write | Basis |
|---|---|---|
| `orders` | Read | `WHERE status IN ('PENDING_PAYMENT', 'PAYMENT_PROCESSING') AND expires_at < now()` (index `orders_status_expires_idx`) |
| `orders` | Update | `SET status = 'EXPIRED' WHERE id = ? AND status = <old status>` |
| `slots` | Update | `available = available + quantity` for each item |
| `order_status_history` | Insert | `→ EXPIRED`, `changed_by = 'system'`, `reason = 'pay time passed'` |
| `shedlock` | Update | the lock row for this job |

---

## A09 `POST /api/v1/orders/{reference}/payments`: start a payment 🕓 Step 4

- **Headers:** `X-User-Id: 1`, `Idempotency-Key: <unique text>`.
- **Request:** `POST /api/v1/orders/K7M2Q9XA4BZT/payments`. **No body**: the amount comes from the order (R6).
- **Response:** `201`
  ```json
  {
    "providerPaymentId": "fake_pay_8f3a1c",
    "status": "CREATED",
    "amount": 100.00,
    "currency": "AED",
    "paymentUrl": "http://localhost:8080/fake-gateway/pay/fake_pay_8f3a1c"
  }
  ```
- **Rules:**
  - The order must be `PENDING_PAYMENT` and not past `expiresAt`.
  - The order moves to `PAYMENT_PROCESSING`.
  - The same `Idempotency-Key` sent again returns the same saved response. No second payment is created (R8).
  - The order does **not** become `PAID` here. Only the webhook (A11) can do that (R9).
- **Tables:**

| Table | Read / write | Basis |
|---|---|---|
| `orders` | Read + update | `WHERE reference = ? AND user_id = 1`, then `status = 'PAYMENT_PROCESSING'` |
| `payments` | Insert | `amount = orders.total`, `status = 'CREATED'`, `provider = 'FAKE'` |
| `order_status_history` | Insert | `PENDING_PAYMENT → PAYMENT_PROCESSING` |
| `idempotency_keys` | Insert / read | `WHERE user_id = 1 AND idempotency_key = ?` |

- **Errors:**
  - `400 IDEMPOTENCY_KEY_MISSING`.
  - `404 NOT_FOUND`: no such order, or another user's order.
  - `409 INVALID_STATE_TRANSITION`: the order is not `PENDING_PAYMENT`.
  - `409 REQUEST_IN_PROGRESS`: the same key is still being processed.
  - `410 ORDER_EXPIRED`.
  - `422 IDEMPOTENCY_KEY_REUSED`: the same key was used with a different request.

---

## A10 `GET /fake-gateway/pay/{providerPaymentId}?outcome=success|fail`: fake payment page 🕓 Step 4–5

- **What:** simulates the outside payment company. It would not exist in production.
- **Request:** `GET /fake-gateway/pay/fake_pay_8f3a1c?outcome=success`. No headers.
- **Response:** `200`
  ```json
  { "providerPaymentId": "fake_pay_8f3a1c", "outcome": "success", "webhookSent": true }
  ```
- **Rules:**
  - Step 4: a stub that only answers.
  - Step 5: it also sends a **signed** `POST` to A11, as a real gateway does.
- **Tables:**

| Table | Read / write | Basis |
|---|---|---|
| `payments` | Read | `WHERE provider_payment_id = 'fake_pay_8f3a1c'` (to know the amount) |

- **Errors:** `404 NOT_FOUND`: unknown payment id. `400 VALIDATION_FAILED`: `outcome` is not `success` or `fail`.

---

## A11 `POST /webhooks/fake-gateway`: payment result from the gateway 🕓 Step 5

- **Called by:** the payment gateway (A10), never the customer.
- **Headers:** `X-Signature: t=1765101600,v1=<hex>`.
- **Request body:**
  ```json
  { "eventId": "evt_5c2e9a", "type": "payment.succeeded", "providerPaymentId": "fake_pay_8f3a1c", "amount": 100.00 }
  ```
  (`type` is `payment.succeeded` or `payment.failed`.)
- **Response:** `200`
  ```json
  { "received": true }
  ```
- **Rules:**
  - The signature must match: HMAC-SHA256 of `t + "." + raw body` with `payment.webhook-secret`. An old timestamp is refused too.
  - The same `eventId` twice is handled only once (R9).
  - Succeeded: payment → `SUCCEEDED`, order `PAYMENT_PROCESSING → PAID`.
  - Failed: payment → `FAILED`, order goes back to `PENDING_PAYMENT`.
  - Late payment: if the order is already `EXPIRED`, it **stays** `EXPIRED`. The payment is saved and the app logs `WARN LATE_PAYMENT refund needed` (R10).
- **Tables:**

| Table | Read / write | Basis |
|---|---|---|
| `webhook_events` | Insert | unique `event_id`. A duplicate is found here and ignored |
| `payments` | Update | `WHERE provider_payment_id = ?` → `SUCCEEDED` or `FAILED` |
| `orders` | Update | `PAID` or `PENDING_PAYMENT`, only from `PAYMENT_PROCESSING` |
| `order_status_history` | Insert | `changed_by = 'webhook'` |

- **Errors:** `403 INVALID_SIGNATURE`: wrong or missing signature, or an old timestamp.

---

## Summary

| API | Method + URL | Module | Status |
|---|---|---|---|
| A01 | `GET /actuator/health` | Platform | ✅ |
| A02 | `GET /api/v1/activities` | Catalog | ✅ |
| A03 | `GET /api/v1/activities/{id}` | Catalog | ✅ |
| A04 | `GET /api/v1/activities/{id}/slots?date=` | Catalog | ✅ |
| A05 | `POST /api/v1/orders` | Booking | ✅ |
| A06 | `GET /api/v1/orders/{reference}` | Booking | ✅ |
| A07 | `GET /api/v1/me/orders` | Booking | ✅ |
| A08 | `POST /api/v1/orders/{reference}/cancel` | Booking | 🕓 Step 3 |
| A09 | `POST /api/v1/orders/{reference}/payments` | Payments | 🕓 Step 4 |
| A10 | `GET /fake-gateway/pay/{id}` | Fake gateway | 🕓 Step 4–5 |
| A11 | `POST /webhooks/fake-gateway` | Webhook | 🕓 Step 5 |
