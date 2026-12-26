# CineBook interview guide

Start by following a booking from the browser to MongoDB. Show how CineBook keeps a multi-seat hold consistent, then explain what happens when two customers race. All Java paths below start at `src/main/java/com/project/moviebooking/`, unless specified.

## Java and object-oriented design

A class defines state and operations. A seat object represents one seat in a particular show. Encapsulation keeps state and related behavior together. The service still has to protect invariants across many objects and documents, because generated setters remain available.

```java
seat.hold(userId);
seat.setBookingId(booking.getId());
```

In `model/Seat.java`, `hold` updates the occupied flag and owner. In `service/impl/BookingServiceImpl.java`, the service assigns the reservation ID and persists the whole change inside the transaction. This keeps the object operation small and gives the service enough context to coordinate the write. A more restrictive model could combine these two calls and hide mutable setters.

An interface defines a contract. An abstract class can provide common implementation and state. In `patterns/PaymentStrategy.java`, each strategy provides its name and validation rule. In `patterns/AbstractTicket.java`, shared ticket fields and operations are inherited by regular, premium, and VIP ticket classes. `patterns/TicketFactory.java` returns the abstract type. The booking service can read shared properties without knowing which subtype it received. The persisted ticket is a single MongoDB document shape.

Java collections encode useful rules. `List<String>` preserves the order of seat labels. `Set<String> uniqueSeats = Set.copyOf(requested)` lets the service compare the distinct count with the request count. Generics make repositories and API envelopes type-safe. Streams filter and map seats when recomputing counters. MongoDB still owns transaction consistency. A `ConcurrentHashMap` could coordinate threads accessing one in-memory map in a single JVM. The old hold manager used one, but the database writes happened separately. The map was removed because a restarted process or another instance would see different state.

## Spring Boot and REST

Spring supplies dependency injection, transactions, scheduling and MVC. Spring Boot starts the application and configures common components based on the dependencies and settings. The application context holds the Spring beans. Component scanning starts from `MoviebookingApplication` and discovers stereotypes below that package. Constructor injection makes the dependencies explicit in a service such as `BookingServiceImpl`. Lombok generates the constructor for its required fields.

```java
@Bean
MongoTransactionManager transactionManager(MongoDatabaseFactory databaseFactory) {
    return new MongoTransactionManager(databaseFactory);
}
```

In `config/MongoTransactions.java`, the bean registers MongoDB transaction support. Spring injects the factory configured from the MongoDB URI. At runtime, a transactional method called through its Spring proxy opens or joins a database transaction. The default Spring proxy approach means direct self-invocation bypasses the transactional interceptor. The expiry scheduler therefore calls a public service method through its injected bean.

A controller maps the HTTP request. A service owns business rules. A repository maps persistence access. A DTO limits what clients can send or receive. In `controller/BookingController.java`, `@RestController` enables JSON response mapping, `@RequestMapping` scopes paths, `@PostMapping` maps a method, and `@Valid` applies Bean Validation to `BookingRequest`. The controller delegates through `BookingFacade`. `exception/GlobalExceptionHandler.java` translates validation, ownership and transaction conflicts to API responses. Some older admin routes still accept maps and other endpoints still serialize persistence models with selected fields omitted.

## Spring Security

Authentication establishes identity. Authorization decides what that identity may do. `config/SecurityConfig.java` adds `JwtAuthFilter` before Spring's username/password filter, sets stateless session policy, allows public catalog reads and requires `ADMIN` for admin routes. The filter reads the bearer value, validates its signature and expiration with JJWT and loads the current active user. Current privileges come from the persisted account role. A copied JWT remains usable until expiration while the account remains active. Browser logout clears local state.

```java
user.setPassword(passwordEncoder.encode(request.getPassword()));
user.setRole("USER");
```

In `service/AuthService.java`, the password is hashed with BCrypt. Login uses `matches`, so it never decrypts a password. `config/DataLoader.java` has an independent admin initialization path with environment settings. `controller/TicketController.java` checks the authenticated principal's user ID against the ticket owner. Similar checks protect booking and payment reads. CORS limits permitted browser origins. It does not grant or replace authentication.

## MongoDB and concurrency

MongoDB groups JSON-like documents into collections. `repository/SeatRepository.java` declares derived queries and inherits typed CRUD from Spring Data. The compound seat index in `model/Seat.java` prevents two seat documents with the same show and label. The booking index supports the scheduler's ordered deadline query. A single MongoDB document write is atomic. Seat, show, booking, payment, and ticket records span documents, so transaction boundaries are necessary.

```java
@Transactional
public Booking createBooking(BookingRequest request, String userId) {
    // The method reads the show and validates the complete seat list before writing.
    // See BookingServiceImpl for hold identity, persistence and counter calculation.
}
```

A race condition occurs when behavior changes with request timing. Two requests can read the same available seat before either writes. The critical section spans reading the seats, setting their owner, writing the show counters and inserting the booking. MongoDB snapshot isolation and write conflict detection make competing writes abort instead of silently overwriting each other. In CineBook, a show is also a write target for its counts. That can reject concurrent requests for disjoint seats in one show. The client receives HTTP 409, refreshes and can retry. A single-node replica set supports this behavior locally and provides no high availability.

`BookingHoldExpiration` obtains overdue booking IDs and visits each ID independently. `expireBooking` rereads the status and expiry within a transaction. Its release code checks the booking ID attached to a seat. The legacy fallback requires a user match and no other active claim when a stored seat predates booking IDs. A MongoDB transaction keeps a failed release from partially changing counters or the booking lifecycle.

## Booking, payments, patterns, and testing

`patterns/state/BookingContext.java` stores allowed transition pairs in a map. The payment service verifies `PENDING` and a future hold deadline, then uses the stored total. The demo validator is chosen by `PaymentStrategyFactory`. `PaymentProxy` validates the gateway call and `PaymentGatewayAdapter` maps its parameters to a local simulator. The successful payment, booking confirmation and ticket share a transaction. Two concurrent confirmations write the same booking, which makes the losing transaction roll back. Repeating payment after confirmation returns a conflict. This prevents duplicate effects and is distinct from a replay API that returns the first response for a supplied idempotency key.

The Builder initializes a pending booking with required fields. The ticket Factory chooses a subtype. The Facade aggregates entry points for controllers. The Observer workflow defers the simulated confirmation until after commit. `@TransactionalEventListener` in `NotificationService` receives the completion event. The ordered cancellation Chain checks booking state and showtime and assigns a refund percentage. The decorator and alternative booking templates remain academic examples. They do not drive the normal reservation price or booking sequence.

SOLID is a design vocabulary. Single responsibility separates pricing, authentication, and authorization checks. Open/closed is illustrated where payment validation uses registered strategies, although adding a method still requires updating the supported methods and checkout. Substitution is illustrated by ticket subclasses sharing a common contract. Interface segregation matters where controllers need a small view of services. Dependency inversion appears through injected repositories and service interfaces, while some older controllers still access persistence directly. Explain concrete trade-offs instead of assigning a principle to every class.

### Tests and CI

`src/test/java/com/project/moviebooking/BookingRulesTest.java` checks rules in isolation. The MockMvc suite sends HTTP-shaped requests with real Spring Security and MongoDB persistence. The concurrency tests use two worker threads and two latches to start requests together, then inspect stored documents. Mockito can substitute a dependency so a unit test can arrange specific interactions or failure responses. The race tests deliberately use actual MongoDB because mock repositories cannot demonstrate its transaction semantics. `.github/workflows/ci.yml` starts its own replica set, runs Maven verify, and builds the frontend with pinned lockfile dependencies.

## Basic interview questions

1. **What is a booking object?** It is an instance of `Booking` containing a customer, show, seat labels, server-calculated total, hold deadline, and status.
2. **What is the job of a controller?** It binds HTTP input and delegates operations. For example, `PaymentController` calls through the facade to the payment service.
3. **What is the difference between Spring and Spring Boot?** Spring provides the application model and infrastructure. Boot configures and starts it using dependency and property conventions.
4. **What is dependency injection?** The application context supplies a bean's dependencies through its constructor. A booking service does not instantiate its own repositories.
5. **What is a Spring bean?** An object managed in the application context, such as the transaction manager or a component-scanned controller.
6. **What does Lombok do?** It generates Java boilerplate during compilation. `@RequiredArgsConstructor` supplies constructors for required fields.
7. **Why use a DTO for registration?** It restricts client input and applies validation before persistence. The response DTO omits the password.
8. **Where do you use an interface?** `PaymentStrategy` defines a small method and validation contract. Strategies are injected and selected by method name.
9. **Where does inheritance appear?** Regular, premium, and VIP ticket types inherit shared properties from `AbstractTicket`.
10. **What is polymorphism in this project?** The factory returns an abstract ticket, and the service uses its shared fields regardless of the subtype.
11. **Why compare a List and Set size?** A set collapses duplicates so a repeated seat label can be rejected before changing storage or pricing.
12. **How do you authenticate?** The controller accepts login credentials, the service verifies BCrypt and an active account, and JJWT issues a signed token.
13. **What is authorization?** It restricts operations by role and ownership after authentication. A customer lacks admin access and can read only their own tickets.
14. **Where is pricing calculated?** Seat documents provide their current prices and `PricingService` applies a ?20 fee per seat. Checkout uses the saved total.

## Intermediate interview questions

15. **How does a JWT reach the backend?** Axios adds it to the `Authorization: Bearer` header. The filter validates it and sets the security context.
16. **Why does the filter load the role from MongoDB?** A role or active status might have changed since issuance. Each request obtains the current privileges.
17. **Can a registration request choose the admin role?** The service explicitly sets the customer role. Bootstrap uses a separate environment-driven path.
18. **How is a password verified?** BCrypt `matches` checks the submitted password against the stored salted hash. No reversible password is stored.
19. **What is a domain state transition?** A legal change in booking status. The transition table permits pending to become confirmed, cancelled, or expired.
20. **What is the difference between expiration and cancellation?** Expiration is a deadline-driven transition for a pending hold. Cancellation is an owner request evaluated by policy.
21. **Are there two timeout mechanisms?** The hold deadline is configured once and persisted. Both payment and scheduled expiry consult it.
22. **Where are exceptions mapped to HTTP?** The global advice handles validation, ownership and transient transaction conflicts. Security also responds before controllers when a route requires authentication.
23. **When is the show counter recalculated?** Creation, cancellation and expiry recompute it from transactional seat reads and write it with the booking change.
24. **What does the Adapter translate?** It maps payment methods and parameters to the simulator's terminology and unwraps its transaction reference.
25. **What problem does the Builder solve?** It gathers booking creation inputs and initializes dependent values such as the deadline and pending state.
26. **What problem does the Facade solve?** It gives controllers entry points to related booking, payment and ticket services while keeping their implementations independent.
27. **How are refund amounts calculated?** `RefundService` multiplies the stored total by the percentage supplied by the cancellation chain.
28. **What does a repository derived query do?** Spring Data parses a name such as `findByShowIdAndSeatNumberIn` into a MongoDB query.
29. **Why does the QR contain a reference?** It identifies the ticket without embedding the customer's password, payment data, or contact information. The app still protects the private lookup.

## Advanced interview questions

30. **Why does `saveAll` alone fail to protect multiple seats?** It persists a collection of records. The atomic unit also includes the booking and show and is provided by the surrounding transaction.
31. **Why does concurrency require testing two users?** Same-user duplicate checks could hide the race. Distinct users exercise contention for one physical seat.
32. **How is database consistency checked after a failed reservation?** The test reads the booking, seat owner IDs, and show count and checks they agree with the sole successful response.
33. **What if payment and expiry happen together?** Each checks the hold and writes the same booking. Conflicting changes abort one transaction, and only the committed state remains.
34. **What prevents an old release from unbooking a newer reservation?** Newly written seats carry the reservation's ID. Release compares that ID and rereads the source booking's status.
35. **How does a multi-document transaction get activated?** The Spring transaction proxy uses the registered `MongoTransactionManager`. Repository operations participate in its bound session.
36. **Why a replica set?** MongoDB transactions require a replica-set or sharded topology. A local single-node replica set is sufficient for integration tests.
37. **What could go wrong with adding `synchronized`?** It only coordinates threads sharing that monitor in one JVM and leaves cross-process and partial-write behavior unresolved.
38. **Is duplicate payment prevention the same as idempotent replay?** No. CineBook prevents the second effect and can answer 409. A replay design would store a client operation key and return the prior result.
39. **Why publish confirmation after commit?** A notification should correspond to a persisted confirmation and ticket. The after-commit listener avoids a simulated send from a transaction that later rolls back.
40. **Could an after-commit notification be lost?** Yes. A process can stop after the commit and before the in-process listener finishes. The portfolio version has no durable delivery mechanism.
41. **Which work can still conflict when seats differ?** The shared show document is updated by both transactions. Contention on that document can abort one write and prompt a refresh.
42. **How would a relational model differ?** Tables could enforce relationships through foreign keys and uniqueness via constraints. MongoDB uses indexed documents and application-enforced references in CineBook.
43. **Which tests should use Mockito?** Tests focused on application decisions and collaborator interactions can use mocks. Tests claiming MongoDB rollback and write-conflict guarantees need a real database.
44. **What does CI establish?** Each run builds Java, executes tests against an isolated replica set, and checks that the frontend lockfile installs and compiles.
45. **What is a current scalability limit?** Summary reporting scans demo collections and the show document is a contention point. A bounded and indexed report query would be a later improvement.
