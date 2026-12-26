# CineBook portfolio implementation report

Local branch `improvement/portfolio` extends the original repository history. The original Java, Spring Boot, MongoDB, and React stack is retained.

## Features delivered

- **Reservation and lifecycle.** MongoDB transactions coordinate multi-seat holds, show availability, payment, ticket issuance, expiry, and cancellation. Seat records carry the booking ID. Duplicate labels are rejected before any write. Conflicts are reported as HTTP 409.
- **Payment and refund.** Checkout supplies a server-priced booking ID and a simulated method. A decline can be demonstrated without changing the hold to confirmed. Repeated or conflicting confirmations are rejected. Cancellation records the simulated refund, releases seats, and invalidates the ticket.
- **Authentication.** Customer registration fixes the role server-side. BCrypt is retained. The signing key comes from the environment and is initialized at startup. Admin initialization is opt-in. Filters use the current user role and account state. Booking, payment and ticket reads enforce ownership.
- **Customer UI.** The public catalog uses a cinematic palette, original feature artwork, title search, and genre filtering. Customers can browse showtimes, see accessible seat buttons, enter simulated checkout, read booking history and profile details, and render a printable QR ticket.
- **Administration.** Existing movie, theatre and show features are retained alongside an overview using MongoDB-backed booking, seat, and payment data. The admin show table uses the enriched response and the creation form sends the expected price field.
- **Documentation and CI.** README setup covers a native or Docker replica set. The interview guide contains 45 questions. The walkthrough traces the customer and admin flows. GitHub Actions builds both ends against an independent MongoDB replica set.

## Pattern audit

| Pattern | Finding |
| --- | --- |
| Strategy | Payment method-specific validation and report selection are exercised. The gateway now returns a single simulated transaction reference. |
| Factory | Ticket subtype creation uses the actual stored categories. The payment strategy factory chooses a method validator. |
| Adapter | Translates gateway calls to a local simulator with a different interface. |
| Observer | Confirmation notification starts after database commit. Delivery is in-process and simulated. |
| Facade | Booking controllers use booking, payment, cancellation, and ticket operations through `BookingFacade`. |
| Builder | `BookingBuilder` sets the fields and deadline for a pending booking. |
| State | `BookingContext` validates transitions with a table and is called when booking status changes. The other state-demo classes are not the source of truth for the workflow. |
| Decorator | Optional pricing decorators remain as academic examples. Normal checkout uses stored seat prices and the standard fee. |
| Proxy | `PaymentProxy` validates and delegates to the simulated adapter. Its retry loop is limited to the simulator. |
| Template Method | Alternative booking templates remain academic examples. The live reservation enters `BookingServiceImpl` directly through the facade. |
| Chain of Responsibility | Ordered handlers determine cancellation status, eligibility, and refund percentage. |
| Singleton | The unused manual MongoDB singleton was removed. Spring Boot supplies the shared Mongo client. |

## Verified results

| Check | Result |
| --- | --- |
| Original Maven baseline | 1 context test passed. The original startup initializer ran against the default local database and reset its seeded administrator. The replacement suite uses a dedicated local replica set with randomly named test databases. |
| Final Maven Wrapper verify | **12 passed, 0 failures, 0 errors, 0 skipped** on Java 17 and local MongoDB 8. The executable Spring Boot JAR was built successfully. |
| Clean frontend install and build | `npm ci` and Vite 8.4.6 production build passed. The final clean install reported zero npm advisories at the time of execution. |
| Browser smoke | Chrome loaded registration, login, profile, catalog, showtimes, seat map, checkout, QR ticket, booking history and admin tabs against the running API. The browser selected and reserved a seat, then submitted simulated payment. Cancellation through the API restored availability. |
| Screenshots | [Catalog](screenshots/catalog.png), [seat map](screenshots/seat-map.png), [QR ticket](screenshots/ticket.png), and [admin dashboard](screenshots/administration.png). |
| GitHub Actions | Workflow defined. Hosted execution remains pending. |

## Verification scope

The Java suite uses actual MongoDB transactions, MockMvc and a generated test database name per application context. Assertions cover:

- Winning and losing requests from two authenticated customers racing for the same seat. The stored booking, seat ownership and show counters must match the winning selection.
- Duplicate seat labels and a batch with a nonexistent seat. The rejected batches leave bookings empty, both fixture seats available and the show count unchanged.
- Simulated decline followed by successful retry, cross-customer ownership, repeated payment, expired hold, subsequent re-reservation, cancellation, and refund.
- Two simultaneous payment requests for one hold. Exactly one successful response, one payment record, one ticket, and one confirmed booking are expected.
- Registration and login, admin enforcement, catalog and show creation, a 150-seat public map, and summary API shape.
- State rules, per-seat pricing, payment input validation, ticket factory, and refund calculation in separate unit tests.

## Limitations and remaining work

- Native replica-set testing demonstrates actual local transaction behavior. This single-node setup does not exercise failover.
- Frontend admin coverage includes movie management, theatre and show creation/listing, and monitoring. Some edit/deactivation and seat-price operations remain API-only.
- The upcoming catalog is based on showtimes within the current movie discovery flow. There is no independent coming-soon content model.
- The app uses local show times and a standard generated theatre layout. Some legacy endpoints use map request bodies or persistence-backed response shapes.
- Non-transactional legacy data can contain ambiguous seat ownership. The app leaves ambiguous records alone. Existing installations should review legacy admin roles and rotate old credentials.
- JWTs are stored in the browser. There is no durable notification queue, public ticket scanner, analytics warehouse, or real payment integration.
- The GitHub workflow was added locally. There is no hosted CI result until it runs in GitHub.

## Setup

Use the [README](../README.md) for Windows, Linux and macOS startup, administrator bootstrap, demo seed and test commands.

## Repository metadata

**Suggested description**
Java 17 and Spring Boot cinema booking platform with MongoDB transactions, JWT security, simulated checkout, and a React frontend.

**Suggested topics**
`java`, `spring-boot`, `spring-security`, `mongodb`, `react`, `vite`, `jwt`, `concurrency`, `junit`, `github-actions`

**R?sum? bullets**

- Implemented transactional multi-seat reservations in Spring Boot and MongoDB, with booking-owned inventory, automatic hold expiration, and conflict handling.
- Verified concurrent reservation and payment behavior through MockMvc tests that assert committed booking, seat, payment, and ticket records against a MongoDB replica set.
- Built JWT-protected customer and administrator workflows for a React cinema booking application, including simulated checkout and refunds, QR tickets, and operational reporting.

## Changed files

### Added

- `.github/workflows/ci.yml`
- `docs/CODE_WALKTHROUGH.md`
- `docs/IMPLEMENTATION_REPORT.md`
- `docs/INTERVIEW_GUIDE.md`
- `docs/screenshots/administration.png`
- `docs/screenshots/catalog.png`
- `docs/screenshots/seat-map.png`
- `docs/screenshots/ticket.png`
- `frontend/public/meridian.png`
- `frontend/src/pages/ProfilePage.jsx`
- `src/main/java/com/project/moviebooking/config/MongoTransactions.java`
- `src/main/java/com/project/moviebooking/service/BookingHoldExpiration.java`
- `src/test/java/com/project/moviebooking/BookingRulesTest.java`

### Modified

- `README.md`
- `docs/full-project-report.md`
- `docs/presentation-report.md`
- `frontend/package-lock.json`
- `frontend/package.json`
- `frontend/src/App.jsx`
- `frontend/src/api/axios.js`
- `frontend/src/components/Navbar.jsx`
- `frontend/src/components/ProtectedRoute.jsx`
- `frontend/src/components/Toast.jsx`
- `frontend/src/index.css`
- `frontend/src/main.jsx`
- `frontend/src/pages/AdminDashboard.jsx`
- `frontend/src/pages/AdminLogin.jsx`
- `frontend/src/pages/BookingHistory.jsx`
- `frontend/src/pages/LandingPage.jsx`
- `frontend/src/pages/MovieList.jsx`
- `frontend/src/pages/PaymentPage.jsx`
- `frontend/src/pages/SeatSelection.jsx`
- `frontend/src/pages/ShowSelection.jsx`
- `frontend/src/pages/TicketPage.jsx`
- `frontend/src/pages/UserLogin.jsx`
- `frontend/src/pages/UserRegister.jsx`
- `frontend/src/style.css`
- `src/main/java/com/project/moviebooking/MoviebookingApplication.java`
- `src/main/java/com/project/moviebooking/config/DataLoader.java`
- `src/main/java/com/project/moviebooking/config/JwtAuthFilter.java`
- `src/main/java/com/project/moviebooking/config/JwtUtil.java`
- `src/main/java/com/project/moviebooking/config/SecurityConfig.java`
- `src/main/java/com/project/moviebooking/controller/AdminController.java`
- `src/main/java/com/project/moviebooking/controller/AuthController.java`
- `src/main/java/com/project/moviebooking/controller/BookingController.java`
- `src/main/java/com/project/moviebooking/controller/CancellationController.java`
- `src/main/java/com/project/moviebooking/controller/MovieController.java`
- `src/main/java/com/project/moviebooking/controller/PaymentController.java`
- `src/main/java/com/project/moviebooking/controller/ShowController.java`
- `src/main/java/com/project/moviebooking/controller/TicketController.java`
- `src/main/java/com/project/moviebooking/dto/PaymentRequest.java`
- `src/main/java/com/project/moviebooking/dto/RegisterRequest.java`
- `src/main/java/com/project/moviebooking/exception/GlobalExceptionHandler.java`
- `src/main/java/com/project/moviebooking/model/Booking.java`
- `src/main/java/com/project/moviebooking/model/Seat.java`
- `src/main/java/com/project/moviebooking/model/User.java`
- `src/main/java/com/project/moviebooking/patterns/CardPaymentStrategy.java`
- `src/main/java/com/project/moviebooking/patterns/ExternalPaymentAPI.java`
- `src/main/java/com/project/moviebooking/patterns/NetBankingPaymentStrategy.java`
- `src/main/java/com/project/moviebooking/patterns/PaymentContext.java`
- `src/main/java/com/project/moviebooking/patterns/PaymentGatewayAdapter.java`
- `src/main/java/com/project/moviebooking/patterns/PaymentStrategy.java`
- `src/main/java/com/project/moviebooking/patterns/TicketFactory.java`
- `src/main/java/com/project/moviebooking/patterns/UPIPaymentStrategy.java`
- `src/main/java/com/project/moviebooking/patterns/WalletPaymentStrategy.java`
- `src/main/java/com/project/moviebooking/patterns/chain/WithinTwoHoursHandler.java`
- `src/main/java/com/project/moviebooking/patterns/proxy/PaymentProxy.java`
- `src/main/java/com/project/moviebooking/patterns/report/SummaryReportGenerator.java`
- `src/main/java/com/project/moviebooking/repository/BookingRepository.java`
- `src/main/java/com/project/moviebooking/repository/SeatRepository.java`
- `src/main/java/com/project/moviebooking/service/AuthService.java`
- `src/main/java/com/project/moviebooking/service/NotificationService.java`
- `src/main/java/com/project/moviebooking/service/impl/BookingServiceImpl.java`
- `src/main/java/com/project/moviebooking/service/impl/PaymentServiceImpl.java`
- `src/main/resources/application.properties`
- `src/test/java/com/project/moviebooking/MoviebookingApplicationTests.java`

### Removed

- `mongodb_seed.js`
- `src/main/java/com/project/moviebooking/contracts/ISeatManageable.java`
- `src/main/java/com/project/moviebooking/patterns/MongoDBSingleton.java`
- `src/main/java/com/project/moviebooking/service/SeatLockManager.java`
- `src/main/java/com/project/moviebooking/service/SeatService.java`
