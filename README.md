# tdb-meals-backend

A Java 21 and Spring Boot 3.4 backend service for vegetarian meal coupon pre-orders, order search, concurrency-safe daily meal limits, order cancellation, and IST paisa-exact daily collection reporting for the Travancore Devaswom Board (TDB).

## Tech Stack

- **Language & Framework**: Java 21, Spring Boot 3.4.3 (Web, Data JPA, Validation)
- **Database & Migrations**: Embedded H2 relational database (PostgreSQL-compatible SQL) managed via Flyway (`V1`–`V4`) with `hibernate.ddl-auto=validate`
- **Build & Test**: Maven, JUnit 5, Spring MockMvc

## Prerequisites

- Java 21
- Maven 3.9+

## Running the Application

```bash
mvn spring-boot:run
```

The service listens on `http://localhost:8080`. All endpoints return a consistent JSON error format (`timestamp`, `status`, `code`, `message`, `path`, `details`) on validation, not-found, or business-rule errors.

## Running the Tests

```bash
mvn test
```

The automated suite covers:
- `MealsAndOrdersIntegrationTest`: Meal type management, server-side `BigDecimal` totals, price snapshots, inactive meal rejection, duplicate item validation, and consistent error responses.
- `OrderSearchIntegrationTest`: Phone lookup (including normalized formats), date/status filters, stable `(created_at DESC, id DESC)` pagination with no repeats/gaps, and H2 `EXPLAIN` assertions verifying composite index usage.
- `DailyLimitIntegrationTest`: Daily limit enforcement, 20-thread simultaneous booking against a daily limit of 5 (exact 5/20), atomic multi-item rollback, and 12-thread reverse-ordered multi-item deadlock safety.
- `CancellationAndReportIntegrationTest`: Order cancellation, concurrent cancellation safety, daily limit release, `00:15 IST` day-boundary counting, and paisa-exact finance reconciliation totals.

## API Overview

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `POST` | `/api/v1/centres/{centreId}/meal-types` | Create a vegetarian meal type (optional `dailyLimit`) |
| `GET` | `/api/v1/centres/{centreId}/meal-types` | List meal types (`?activeOnly=true`) |
| `GET` | `/api/v1/centres/{centreId}/meal-types/{mealTypeId}` | Get a meal type by ID |
| `PATCH` | `/api/v1/centres/{centreId}/meal-types/{mealTypeId}` | Update name, price, active flag, or daily limit |
| `POST` | `/api/v1/centres/{centreId}/orders` | Place a meal coupon pre-order (server-calculated total) |
| `GET` | `/api/v1/orders/{orderId}` | Get an order by ID |
| `GET` | `/api/v1/centres/{centreId}/orders` | Paginated search by `date`, `status`, `phone`, `page`, `size` |
| `POST` | `/api/v1/orders/{orderId}/cancel` | Cancel an order and free its daily meal limit |
| `GET` | `/api/v1/centres/{centreId}/reports/daily-collection?date=YYYY-MM-DD` | IST paisa-exact daily collection report by meal type |

## Pull Requests

1. **P1 – Meals and Orders API**: [PR #1](https://github.com/vigneshkrishnan4783/tdb-meals-backend/pull/1) (`feature/p1-meals-and-orders`)
2. **P2 – Order Search & Flyway Migrations**: [PR #2](https://github.com/vigneshkrishnan4783/tdb-meals-backend/pull/2) (`feature/p2-order-search`)
3. **P3 – Daily Limits & Concurrency Control**: [PR #3](https://github.com/vigneshkrishnan4783/tdb-meals-backend/pull/3) (`feature/p3-daily-limits`)
4. **P4 – Cancellation & Daily Collection Report**: [PR #4](https://github.com/vigneshkrishnan4783/tdb-meals-backend/pull/4) (`feature/p4-cancellation-and-reports`)
