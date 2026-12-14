# Chennai Ride App — Core Java OOPs Engine

A complete, dependency-free **Java 17** console ride-hailing engine for Chennai Metro covering Bikes, Autos, Economy Cabs, and Premium Cabs. Built strictly with the JDK, `BigDecimal`-backed `Money`, a deterministic `SimulatedClock`, and a seeded `Random`.

---

## 1. Technology & Ground Rules

- **Java 17** (`javac --release 17`, standard JDK only — no Maven, Gradle, Spring, database, or third-party JARs).
- **Monetary Accuracy**: All rupee calculations use `java.math.BigDecimal` inside the immutable `Money` class (`HALF_UP` to 2 decimals, never `double` for money).
- **Determinism**: All timestamps use `java.time.LocalDateTime` via `SimulatedClock` (starting at `08:30 AM`), and OTP / UPI reference generation uses a seeded `java.util.Random`.

---

## 2. Project Folder Structure

```text
ChennaiRideApp/
├── build.bat
├── build.sh
├── README.md
├── output.txt
└── src/com/ridehailing/
    ├── app/            ChennaiRideApp (main), ChennaiWorld (seed data)
    ├── model/common/   Money, Location, ServiceArea, ChennaiPlaces
    ├── model/user/     User, Customer, Captain, CaptainStatus
    ├── model/vehicle/  Vehicle, Bike, Auto, Cab, CabEconomy, CabPremium, VehicleType
    ├── model/ride/     Ride, RideRequest, RideStatus, FareEstimate, FareReceipt,
    │                   OutstandingFee, CancellationReason, TimelineEntry
    ├── model/payment/  Payable, UpiPayment, CashPayment, WalletPayment,
    │                   PaymentMethod, PaymentStatus
    ├── notification/   Notifier, PushNotifier, SmsNotifier, WhatsAppNotifier,
    │                   NotificationLog, RideEvent
    ├── service/        RideService, MatchingService, FareService, PaymentService,
    │                   EarningsService, RatingService, CaptainService, CustomerService
    ├── time/           SimulatedClock
    ├── exception/      RideHailingException and 10 checked subclasses
    └── check/          SelfCheck (30 automated checks)
```

---

## 3. How to Compile & Run

### Windows (Command Prompt / VS Code Terminal)
```bat
build.bat
```
Or manually:
```bat
mkdir out
dir /s /b src\*.java > sources.txt
javac --release 17 -encoding UTF-8 -d out @sources.txt
del sources.txt
java -Dfile.encoding=UTF-8 -cp out com.ridehailing.app.ChennaiRideApp
java -Dfile.encoding=UTF-8 -cp out com.ridehailing.check.SelfCheck
```

### Linux / macOS
```bash
chmod +x build.sh
./build.sh
```

### Optional Interactive Console Mode
```bat
java -Dfile.encoding=UTF-8 -cp out com.ridehailing.app.ChennaiRideApp --interactive
```

---

## 4. OOPs Concept Mapping (Section 1.3)

| OOPs Concept | Class + Method / Member |
|---|---|
| **Encapsulation** | All fields `private`; `Ride` has **no `setStatus()`** — status transitions occur strictly through `assignCaptain()`, `markArrived()`, `start()`, `changeDestination()`, `endEarly()`, `reachDestination()`, `markPaymentPending()`, `complete()`, and `cancel()`. |
| **Abstraction (abstract class)** | `User` (`getRole()`), `Vehicle` (`getType()`, `baseFare()`, `perKmRate()`, `perMinuteRate()`, `minimumFare()`, `seatCapacity()`, `averageSpeedKmph()`, `peakSpeedKmph()`), and `Cab` (`luggageCapacity()`). |
| **Abstraction (interface)** | `Payable` (`pay(Money)`, `method()`, `status()`, `resultMessage()`) and `Notifier` (`notify(User, RideEvent, String)`, `default handles(RideEvent)`). |
| **Hierarchical inheritance** | `User` -> `Customer`, `Captain`; `Vehicle` -> `Bike`, `Auto`, `Cab`. |
| **Multilevel inheritance** | `Vehicle` -> `Cab` -> `CabEconomy`, `CabPremium`. |
| **Runtime polymorphism** | `Vehicle.calculateBaseFare(double, long)` is written once as `final` and invokes overridden `baseFare()`, `perKmRate()`, `perMinuteRate()`, and `minimumFare()` methods on the concrete subclass. |
| **Dynamic method dispatch** | `PaymentService.processPayment(...)` calls `payable.pay(amount)` through the `Payable` interface without `instanceof`; `RideService.sendNotification(...)` calls `notifier.handles(event)` / `notifier.notify(...)` without checking concrete `Notifier` classes. |
| **Method overloading** | Three chained `Captain` constructors using `this(...)`, two chained `Vehicle` / `Customer` constructors using `this(...)`, three overloaded `Money.of(...)` factories, and three overloaded `RideService.bookRide(...)` methods. |
| **Composition** | `Captain` holds a `private final Vehicle vehicle;` validated non-null at construction and never reassigned. |
| **Aggregation** | `Ride` references `Customer` (via `RideRequest`) and `Captain`, both of which exist independently of any single `Ride`. |
| **Immutability / Value Objects** | `Money`, `Location`, `FareReceipt`, `FareEstimate`, `RideRequest`, `OutstandingFee`, and `TimelineEntry` have `private final` fields, no mutators, and defensive copies (`List.copyOf`). |
| **Enums with fields & methods** | `VehicleType` (`canCarry`), `RideStatus` (`isActive`, `canBeCancelled`), `CaptainStatus` (`canReceiveOffers`), `PaymentMethod` (`isDigital`), `CancellationReason` (nested `Party` enum + `isAllowedFor`). |
| **`static` members** | Auto-increment ID counters in `Customer` (`CUS-1001`), `Captain` (`CAP-2001`), and `Ride` (`RIDE-5001`); constants in `FareService` (`GST_PERCENT`, `COMMISSION_PERCENT`), `ServiceArea`, `ChennaiPlaces`, and `Money.ZERO`; nested `EarningsService.DayEarnings`. |
| **`final` keyword** | `final` classes (`Money`, `Location`, `Bike`, `Auto`, `CabEconomy`, `CabPremium`, `FareReceipt`), `final` methods (`Vehicle.calculateBaseFare`, `User.moveTo`, `User.equals`, `User.hashCode`), `final` fields (`Captain.vehicle`). |
| **`equals()` / `hashCode()` / `toString()`** | Entity equality by `id` in `User` and `Ride`; equality by `registrationNumber` in `Vehicle`; value equality in `Money` (amount) and `Location` (coordinates only). |
| **Custom exceptions** | Checked `RideHailingException` hierarchy with 10 domain subclasses, plus covariant exception narrowing in `WalletPayment.pay` (`InsufficientWalletBalanceException`), `UpiPayment.pay`, and `CashPayment.pay`. |

---

## 5. Exception-Handling Design (Checked vs Unchecked)

- **Checked (`RideHailingException` and its 10 subclasses)** represent **recoverable business outcomes** that callers must explicitly handle and present to users: `InvalidBookingException`, `OutOfServiceAreaException`, `ActiveRideExistsException`, `PaymentPendingException`, `NoCaptainAvailableException`, `CaptainNotEligibleException`, `CaptainBusyException`, `InvalidRideStatusException`, `InvalidOtpException` (carries `attemptsLeft`), and `InsufficientWalletBalanceException` (carries `balance` and `required`).
- **Unchecked (`IllegalArgumentException`, `IllegalStateException`, `UnsupportedOperationException`)** represent **programming mistakes / contract violations** that should never silently occur in valid caller code: negative `Money`, null `Location`, invalid Tamil Nadu plate (`KA-01-AB-1234`), invalid phone format, calling `pay()` twice on a single-use `Payable`, unauthorized customer calling `revealOtpTo()`, or mutating `Customer.getRideHistory()`.

---

## 6. Class Diagram (Mermaid)

```mermaid
classDiagram
    class User {
        <<abstract>>
        -String id
        -String name
        -Location location
        +getRole()* String
        #moveTo(Location)
    }
    class Customer {
        -String upiId
        -Money walletBalance
        -List~Ride~ rideHistory
        -List~OutstandingFee~ outstandingFees
        +debitWallet(Money)
    }
    class Captain {
        -Vehicle vehicle
        -CaptainStatus status
        -Money duesOwed
        +verifyKyc()
        +goOnline(Location, LocalDateTime)
    }
    User <|-- Customer
    User <|-- Captain

    class Vehicle {
        <<abstract>>
        -String registrationNumber
        +calculateBaseFare(double, long) Money
        +travelMinutes(double, boolean, boolean) long
    }
    class Cab {
        <<abstract>>
        +luggageCapacity()* int
    }
    Vehicle <|-- Bike
    Vehicle <|-- Auto
    Vehicle <|-- Cab
    Cab <|-- CabEconomy
    Cab <|-- CabPremium
    Captain *-- Vehicle

    class Ride {
        -String id
        -RideRequest request
        -Captain captain
        -RideStatus status
        -FareReceipt receipt
        +assignCaptain(...)
        +markArrived(...)
        +start(...)
        +complete(...)
        +cancel(...)
    }
    Ride o-- Customer
    Ride o-- Captain

    class Payable {
        <<interface>>
        +pay(Money) PaymentStatus
    }
    Payable <|.. UpiPayment
    Payable <|.. CashPayment
    Payable <|.. WalletPayment

    class Notifier {
        <<interface>>
        +notify(User, RideEvent, String)
        +handles(RideEvent) boolean
    }
    Notifier <|.. PushNotifier
    Notifier <|.. SmsNotifier
    Notifier <|.. WhatsAppNotifier
```

---

## 7. Key Business Rules Implemented

- **Service Area**: Chennai Metro (`12.80–13.20` lat, `80.00–80.32` lon); hotspots (1.5 km around Chennai Central, Koyambedu, Chennai Airport); congested zones (3 km around T. Nagar, Koyambedu, Perungudi, Sholinganallur); peak hours (8–11 AM, 5–9 PM); night hours (11 PM–5 AM).
- **Matching**: 7.5 km radius, max 3 rejections, nearest-first (ties broken by captain ID), all 6 eligibility rules including `₹500` cash-dues block.
- **Fare & Accounting**: Surge capped at `2.0x`, waiting charge after 3 free min (`₹1/min`), 20% night surcharge on `(fareBeforeSurge + surge)`, `FIRSTRIDE` (`₹50` off if trip fare >= `₹100`, floored at vehicle minimum), 5% GST, 20% platform commission on net ride fare and previous fees, balanced end-of-day ledger (`paid == captainEarnings + commission + GST == cash + digital`).
