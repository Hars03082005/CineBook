# CineBook

CineBook is a Java and Spring Boot portfolio project for reserving cinema seats. The central problem is keeping a group of seats, show availability, and the booking record consistent when customers book at the same time. The React app covers discovery, seat selection, simulated checkout, digital tickets, and cinema administration.

## Screenshots

Captured from the running application using the fictional demo catalog.

![CineBook catalog and featured film](docs/screenshots/catalog.png)

[Seat selection](docs/screenshots/seat-map.png) ? [Digital ticket](docs/screenshots/ticket.png) ? [Admin overview](docs/screenshots/administration.png)

## Stack

Java 17, Spring Boot 3.3, Spring Security, Spring Data MongoDB, Maven Wrapper, JWT, BCrypt, React 18, React Router, Axios, and Vite. Tests use JUnit 5, Spring Boot Test, MockMvc, and an isolated MongoDB replica set.

## Run locally

Install Java 17, Node 24, and either Docker or MongoDB with `mongosh`. Run commands from the repository root unless indicated.

**MongoDB with Docker**

```sh
docker run -d --name cinebook-mongo -p 127.0.0.1:27028:27017 mongo:8 --replSet rs0 --bind_ip_all
docker exec cinebook-mongo mongosh --eval 'rs.initiate({_id:"rs0",members:[{_id:0,host:"localhost:27017"}]})'
docker exec cinebook-mongo mongosh --quiet --eval 'db.hello().isWritablePrimary'
```

Wait for the last command to return `true`. On later runs, use `docker start cinebook-mongo`. The application connects to the published port with `directConnection=true`.

**MongoDB installed locally**

Use a dedicated folder and port to avoid changing an existing MongoDB service. In Windows PowerShell, Linux, or macOS, create a directory such as `target/mongo-local`, then run:

```sh
mongod --dbpath target/mongo-local --port 27028 --bind_ip 127.0.0.1 --replSet rs0
```

If `mongod` is outside PATH, use the installed executable's full path. In a second terminal, connect with `mongosh --port 27028` and run:

```javascript
rs.initiate({ _id: "rs0", members: [{ _id: 0, host: "localhost:27028" }] })
db.hello().isWritablePrimary
```

**Backend on Windows PowerShell**

```powershell
$bytes = New-Object byte[] 48
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
$env:CINEBOOK_DEMO_SEED = 'true'
.\mvnw.cmd spring-boot:run
```

**Backend on Linux or macOS**

```sh
export JWT_SECRET="$(openssl rand -base64 48)"
export CINEBOOK_DEMO_SEED=true
bash mvnw spring-boot:run
```

**Frontend in a separate terminal**

```sh
cd frontend
npm ci
npm run dev
```

Open `http://localhost:3000`. Vite proxies `/api` to port 8080. A production static server needs a matching API route and SPA history fallback.

| Environment variable | Default and purpose |
| --- | --- |
| `MONGODB_URI` | `mongodb://localhost:27028/moviebooking?replicaSet=rs0&directConnection=true` |
| `JWT_SECRET` | Required. Use a private random value of at least 32 UTF-8 bytes. |
| `JWT_EXPIRATION_MS` | `3600000` |
| `CINEBOOK_HOLD_MINUTES` | `10`, capped at show start |
| `CINEBOOK_EXPIRATION_SCAN_MS` | `15000` |
| `CINEBOOK_CORS_ORIGINS` | `http://localhost:5173,http://localhost:3000` |
| `CINEBOOK_DEMO_SEED` | `false`. Set `true` on a fresh demo database to populate the fictional catalog with near-term shows. |
| `CINEBOOK_ADMIN_EMAIL`, `CINEBOOK_ADMIN_PASSWORD` | Optional pair. Set both before first startup of a new admin account. |
| `CINEBOOK_TEST_MONGO_HOST` | `localhost:27028`. Tests create a separate database with a generated name. |
| `PORT` | `8080` |

Administrator initialization creates an account for an unused email. Choose a unique password of at least 12 characters and at most 72 UTF-8 bytes. Remove the initialization variables after the account is created. If upgrading a database previously run with CineBook's default administrator, disable that legacy account or rotate its password before exposing the app. Earlier versions also allowed client-selected roles in the service layer. Review existing admin accounts before reuse.

The demo seed leaves existing catalog data in place. For a clean demo schedule, point `MONGODB_URI` at a new database. The original feature image belongs to the fictional film *The Last Meridian*. Payments and refunds are simulated. Checkout only sends the booking reference, method, and optional demo decline flag.

## Architecture

```mermaid
flowchart LR
  React --> Axios --> Security["Spring Security + JWT filter"]
  Security --> Controllers --> Services
  Services --> Repositories --> MongoDB["MongoDB replica set"]
  Scheduler["Hold expiry scheduler"] --> Services
  Services --> Notifications["After-commit confirmation listeners"]
```

Under `src/main/java/com/project/moviebooking`, `config` handles security, Mongo transaction wiring, and initialization. `controller` maps HTTP requests. `dto` and `exception` define request validation and responses. `service` and `service/impl` implement workflows. `repository` handles persistence. `model` contains MongoDB documents, and `patterns` holds reusable workflow components.

MongoDB stores documents and references across collections. Shows reference movies and theatres. Seats reference shows and store an optional booking ID. Bookings reference the customer, show, movie, theatre, and seat numbers. Payments and tickets link to the booking. MongoDB was retained for compatibility with the existing repository. A relational design could express several relationships as foreign keys. CineBook enforces them in service flows and uses MongoDB transactions for coordinated writes. Indexes cover unique email, unique show/seat, and overdue booking lookup.

### Reservation and payment

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> CONFIRMED : simulated payment succeeds
    PENDING --> EXPIRED : hold reaches deadline
    PENDING --> CANCELLED : customer cancels
    CONFIRMED --> CANCELLED : cancellation policy allows
```

1. A request validates distinct seat labels and reads the seats for one show inside a transaction. The server prices the group and assigns one reservation ID.
2. The transaction writes the seats, availability counters and pending booking. A competing write to the same seats or show can abort and return HTTP 409. The customer can refresh against current availability.
3. Checkout verifies the booking owner and deadline. Successful simulated payment, confirmation, and ticket issuance commit together. A simulated decline leaves an active hold available for retry.
4. The scheduler finds overdue pending bookings and rechecks each in its own transaction. Cancellation and expiry release only seats owned by that reservation. For legacy seats without a reservation ID, release requires a matching owner and no competing active booking for the seat.
5. Cancellation records the simulated refund and invalidates the ticket. The current policy is 50% more than two hours before showtime, 0% within two hours, and no cancellation once the show starts.

### Authentication and API

Registration always creates a customer. Login verifies the BCrypt hash and returns a JWT. Axios sends it as a bearer token. The filter checks the signature and expiry and reads the current account role from MongoDB. Admin APIs require `ADMIN`. Booking, payment, and ticket detail endpoints check ownership.

| API | Access and purpose |
| --- | --- |
| `POST /api/auth/register`, `POST /api/auth/login` | Public account creation and login |
| `GET /api/auth/profile` | Signed-in account profile |
| `GET /api/movies`, `GET /api/movies/{id}` | Public catalog and movie details |
| `GET /api/shows/movie/{movieId}`, `GET /api/shows/{showId}/seats` | Public showtimes and seat map |
| `POST /api/bookings`, `GET /api/bookings/my`, `GET /api/bookings/{id}` | Create and read customer bookings |
| `GET /api/bookings/{id}/cancellation-preview`, `PUT /api/bookings/{id}/cancel` | Owner-only cancellation workflow |
| `POST /api/payments/process`, `GET /api/payments/booking/{id}` | Simulated payment and owner-only details |
| `GET /api/tickets/{id}`, `GET /api/tickets/booking/{id}` | Private digital ticket |
| `/api/admin/movies`, `/api/admin/theatres`, `/api/admin/shows`, `/api/admin/seats/{id}` | Admin catalog and seat operations |
| `GET /api/admin/bookings/monitor`, `GET /api/admin/refunds`, `GET /api/admin/reports/summary` | Admin operations and reporting |

### Design patterns exercised

| Pattern | In CineBook |
| --- | --- |
| Facade | `BookingFacade` provides controller-facing booking, payment, and ticket operations. |
| Strategy and selection factory | `PaymentStrategyFactory` chooses validation by demo method. Report generation also selects a generator by report type. |
| Adapter and proxy | `PaymentGatewayAdapter` translates to the local simulator's method and response format. `PaymentProxy` validates and delegates to it. |
| Factory and Builder | `TicketFactory` creates a ticket subtype using stored seat categories. `BookingBuilder` initializes a pending booking and hold deadline. |
| Observer | The confirmation event reaches the notification bridge after commit. The existing listeners simulate email and SMS. |
| Chain of Responsibility | Ordered cancellation handlers evaluate state, showtime, policy, and refund context. |
| State transitions | `BookingContext` validates transition pairs with a table. |

## Tests

Run `./mvnw.cmd verify` on Windows PowerShell or `bash mvnw verify` on Linux/macOS with the test replica set running. Run `npm ci` then `npm run build` in `frontend`. GitHub Actions provisions its own MongoDB container and runs both builds.

Coverage includes concurrent cross-user seat reservation, failed multi-seat requests, duplicate and concurrent payment, simulated decline and retry, expiration, cancellation, refund, and ownership. See the [implementation report](docs/IMPLEMENTATION_REPORT.md) for verified results.

## Limitations

- A single-node replica set supports transactions for local development and has no failover. Write conflicts can also occur between separate seats in the same show because the show counters share one document.
- Ambiguous legacy seat ownership requires administrative reconciliation. Startup reports duplicate values that prevent a unique index from building. Back up the existing database before reconciling.
- The app uses a browser-stored bearer token. Deploy with HTTPS and review token storage, rate limiting, expiration, and operations before any public deployment.
- Seat maps use one standard generated layout. Report totals scan the demo collections. The app stores local show times and assumes a consistent timezone between server and browser.
- QR codes encode a ticket reference. Ticket lookup requires the signed-in owner. The demo does not have a theatre scanner workflow.
- Notifications and financial transactions are simulations.

[Interview guide](docs/INTERVIEW_GUIDE.md) ? [Code walkthrough](docs/CODE_WALKTHROUGH.md) ? [Implementation report](docs/IMPLEMENTATION_REPORT.md)
