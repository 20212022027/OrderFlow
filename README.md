# OrderFlow

![Backend CI](https://github.com/20212022027/OrderFlow/actions/workflows/backend-ci.yml/badge.svg?branch=main)

OrderFlow is a native Android order and courier management system with a Kotlin/Ktor REST backend, PostgreSQL persistence, and a Docker Compose observability stack. It supports the workflow from product and customer registration to delivery, payment recording, courier earnings and withdrawal confirmation.

The project was developed as part of the Software Deployment and Maintenance (ESOF401) course.

## 1. Project Overview

OrderFlow supports two primary user roles:

### Manager

- Create and manage courier accounts.
- Create and manage products.
- Manage customers and their order history.
- Create, edit and manage orders, including self pickup and prepaid delivery.
- Owner-only staff manager administration.
- Upload product and profile photos.
- Review financial history and analytics; import products/customers and export CSV reports.
- Track delivery status.
- Register customer payments.
- Monitor courier wallets.
- Manage withdrawal requests.
- Receive in-app notifications and optional Firebase push alerts.

### Courier

- View available orders.
- Accept and release orders.
- Start and complete deliveries.
- Register customer payments.
- View delivery history.
- Track earnings and wallet balance.
- Request withdrawals.
- Receive in-app notifications and optional Firebase push alerts.

## 2. Technology Stack

| Technology | Purpose |
|---|---|
| Kotlin | Programming language |
| Jetpack Compose | Android application |
| Ktor | Backend REST API |
| PostgreSQL 17 | Relational database |
| HikariCP | Database connection pooling |
| Flyway | Database migrations |
| JWT | Authentication |
| PBKDF2 | Password hashing |
| Gradle | Build automation |
| Docker | Containerization |
| Docker Compose | Local service orchestration |
| GitHub Actions | Continuous integration |
| Micrometer | Application metrics |
| Prometheus | Metrics collection |
| Grafana | Monitoring dashboards |
| Loki | Centralized log storage |
| Grafana Alloy | Container log collection |
| Logback | Structured JSON logging |
| Retrofit / OkHttp | Android REST client |
| Firebase Cloud Messaging (optional) | Remote notification transport |

## 3. System Architecture

```mermaid
flowchart TD
    A["Android / Jetpack Compose"] -->|"REST / JWT"| B["Ktor Backend API"]
    B -.->|"Optional FCM HTTP v1"| I["Firebase Cloud Messaging"]
    I -.->|"Push alerts"| A
    B --> C["PostgreSQL"]
    B --> D["Application Logs"]
    E["Prometheus"] -->|"Scrape /metrics"| B
    D --> F["Grafana Alloy"]
    F --> G["Loki"]
    H["Grafana"] -->|"Query metrics"| E
    H -->|"Query logs"| G
```

The Android app consumes authenticated REST endpoints. The backend communicates with PostgreSQL. Flyway manages database schema migrations.

Prometheus collects application metrics, while Grafana Alloy collects backend container logs and forwards them to Loki.

Grafana provides dashboards for both metrics and logs.

## 4. Project Structure

```text
OrderFlow/
├── .github/
│   └── workflows/
│       └── backend-ci.yml
├── app/
├── backend/
│   ├── src/
│   │   ├── main/
│   │   └── test/
│   ├── Dockerfile
│   ├── .dockerignore
│   └── build.gradle.kts
├── monitoring/
│   ├── prometheus/
│   │   └── prometheus.yml
│   ├── grafana/
│   │   ├── dashboards/
│   │   │   ├── orderflow-dashboard.json
│   │   │   └── orderflow-logging-dashboard.json
│   │   └── provisioning/
│   │       ├── dashboards/
│   │       │   └── dashboards.yml
│   │       └── datasources/
│   │           ├── prometheus.yml
│   │           └── loki.yml
│   ├── loki/
│   │   └── loki-config.yml
│   └── alloy/
│       └── config.alloy
├── gradle/
├── docker-compose.yml
├── .env.example
├── .gitignore
└── README.md
```

## 5. Getting Started

### Prerequisites

- Git
- Docker
- Docker Compose V2
- Java 21 for local backend development
- Android Studio for Android development

### Clone the Repository

```bash
git clone https://github.com/20212022027/OrderFlow.git
cd OrderFlow
```

### Environment Configuration

Create a local `.env` file using `.env.example`.

Windows PowerShell:

```powershell
Copy-Item .env.example .env
```

Linux or macOS:

```bash
cp .env.example .env
```

Configure the following environment variables:

| Variable | Description |
|---|---|
| POSTGRES_PASSWORD | PostgreSQL database password |
| JWT_SECRET | Base64-encoded signing key containing at least 32 random bytes |
| GRAFANA_ADMIN_USER | Grafana administrator username |
| GRAFANA_ADMIN_PASSWORD | Grafana administrator password |

Use strong, unique values for all secrets.

The `.env` file must not be committed to GitHub.

### Start the Application

```bash
docker compose config --quiet
docker compose up -d --build
```

Check the running containers:

```bash
docker compose ps
```

To stop the services without deleting persistent data:

```bash
docker compose stop
```

To remove the containers while preserving named volumes:

```bash
docker compose down
```

Do not use `docker compose down -v` unless permanent deletion of stored data is intended.


### Android demonstration

Use Android Studio with the SDK required by `app/build.gradle.kts` (compile/target SDK 37, minimum SDK 26). The debug build defaults to `http://10.0.2.2:8080/` for the standard Android emulator. For a USB-connected device or emulator using ADB reverse, build with:

```powershell
.\gradlew.bat :app:assembleDebug '-PorderflowDebugBaseUrl=http://127.0.0.1:8080/'
adb devices
adb -s DEVICE_SERIAL reverse tcp:8080 tcp:8080
adb -s DEVICE_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

Replace `DEVICE_SERIAL` with an authorized device ID. Keep the backend running. Grant local-network access if requested. Use separate manager and courier accounts for demonstrating the workflow. The release backend URL is intentionally unconfigured; this is a local academic demonstration, not a public production APK.

### Optional Firebase notifications

Create a Firebase project and register the Android application ID `com.example.orderflow`. Put its client configuration in `app/google-services.json` locally. Enable Cloud Messaging and store the server service-account JSON outside the repository and Docker build context. For a local Compose override, mount that file read-only and set `ORDERFLOW_FIREBASE_CREDENTIALS` to its path inside the container. The non-root backend user must be able to read it. Both configurations must belong to the same Firebase project. Never publish credentials or the local override. Without Firebase credentials the backend and in-app notification history still operate; remote push delivery is best effort and depends on device permissions, Google Play services, connectivity and a valid session.

### Initial Manager Account

Manager account bootstrapping is disabled by default.

When deploying OrderFlow with a new database, the first manager account must be initialized before authenticated business operations can be performed.

Ensure that the application and PostgreSQL are running:

```bash
docker compose up -d --build
docker compose ps
```

Check whether a manager account already exists:

```bash
docker compose exec -T postgres psql -U orderflow_user -d orderflow -c "SELECT EXISTS (SELECT 1 FROM users WHERE role = 'MANAGER');"
```

If the result is true (t), skip the bootstrap procedure.

If the result is false (f), initialize the first manager using the following procedure in Windows PowerShell.

```powershell
$env:MANAGER_FIRST_NAME = Read-Host "First name"
$env:MANAGER_LAST_NAME = Read-Host "Last name"
$env:MANAGER_PHONE = Read-Host "Phone number"
$env:MANAGER_ACCESS_CODE = Read-Host "Access code"

$credential = [System.Management.Automation.PSCredential]::new(
    "manager",
    (Read-Host "Manager password" -AsSecureString)
)

$env:MANAGER_PASSWORD = $credential.GetNetworkCredential().Password

try {
    docker compose run --rm --no-deps `
        --name orderflow-manager-bootstrap `
        -e BOOTSTRAP_MANAGER=true `
        -e MANAGER_FIRST_NAME `
        -e MANAGER_LAST_NAME `
        -e MANAGER_PHONE `
        -e MANAGER_ACCESS_CODE `
        -e MANAGER_PASSWORD `
        backend
}
finally {
    Remove-Item Env:MANAGER_FIRST_NAME -ErrorAction SilentlyContinue
    Remove-Item Env:MANAGER_LAST_NAME -ErrorAction SilentlyContinue
    Remove-Item Env:MANAGER_PHONE -ErrorAction SilentlyContinue
    Remove-Item Env:MANAGER_ACCESS_CODE -ErrorAction SilentlyContinue
    Remove-Item Env:MANAGER_PASSWORD -ErrorAction SilentlyContinue
    Remove-Variable credential -ErrorAction SilentlyContinue
}
```

Wait until the temporary backend instance starts successfully.

Open a second terminal in the project root and verify that the manager account has been created:

```bash
docker compose exec -T postgres psql -U orderflow_user -d orderflow -c "SELECT EXISTS (SELECT 1 FROM users WHERE role = 'MANAGER');"
```

The expected result is true (t).

Stop the temporary bootstrap container:

```bash
docker stop orderflow-manager-bootstrap
```

The regular backend continues running with manager bootstrapping disabled.

#### Bootstrap Environment Variables

| Variable | Description |
|---|---|
| BOOTSTRAP_MANAGER | Enables manager initialization |
| MANAGER_FIRST_NAME | Manager first name |
| MANAGER_LAST_NAME | Manager last name |
| MANAGER_PHONE | Manager phone number |
| MANAGER_ACCESS_CODE | Access code, 6-50 characters |
| MANAGER_PASSWORD | Password, 12-128 characters |

The bootstrap mechanism:

- Creates a manager only when no manager account exists.
- Hashes the password using PBKDF2.
- Creates an active account.
- Uses a database transaction.
- Prevents duplicate manager initialization.

Never commit real manager credentials to GitHub.

Temporary environment variables may be accessible to users with Docker administration privileges. Run this procedure only in a trusted local environment.


## 6. Available Services

| Service | Address |
|---|---|
| Backend API | http://localhost:8080 |
| Health Check | http://localhost:8080/health |
| Readiness Check | http://localhost:8080/ready |
| Application Metrics | http://localhost:8080/metrics |
| PostgreSQL | localhost:5432 |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3000 |
| Loki | http://localhost:3100 |
| Grafana Alloy | http://localhost:12345 |

The services are configured for local development and demonstration.

## 7. Backend API

See [API documentation](docs/API.md) for request examples, newer routes and financial rules. The tables below are a selected overview.

### System Endpoints

| Method | Endpoint | Description |
|---|---|---|
| GET | / | Root endpoint |
| GET | /health | Application liveness |
| GET | /ready | Database readiness |
| GET | /metrics | Prometheus metrics |

### Authentication

| Method | Endpoint | Description |
|---|---|---|
| POST | /auth/login | User authentication |
| GET | /auth/me | Authenticated user information |
| POST | /auth/change-password | Temporary password replacement |

### Manager Endpoints

| Method | Endpoint | Description |
|---|---|---|
| POST | /manager/couriers | Create a courier account |
| GET | /manager/products | List products |
| POST | /manager/products | Create a product |
| GET | /manager/orders | List orders |
| POST | /manager/orders | Create an order |
| GET | /manager/wallets | View courier wallets |
| GET | /manager/withdrawals | View withdrawal requests |

### Courier Endpoints

| Method | Endpoint | Description |
|---|---|---|
| GET | /courier/orders/available | View available orders |
| GET | /courier/orders | View assigned orders |
| PATCH | /courier/orders/{id}/accept | Accept an order |
| PATCH | /courier/orders/{id}/release | Release an order |
| PATCH | /courier/orders/{id}/start | Start delivery |
| PATCH | /courier/orders/{id}/complete | Complete delivery |
| GET | /courier/wallet | View wallet balance |
| GET | /courier/wallet/transactions | View transactions |
| POST | /courier/wallet/withdrawals | Request withdrawal |

Protected endpoints require a valid JWT and appropriate user permissions.

For detailed endpoint documentation, request examples, authentication requirements, and business workflows, see the [REST API Documentation](docs/API.md).

## 8. Database

PostgreSQL is used as the primary database.

The database supports:

- User accounts
- Products
- Orders and order items
- Payments
- Courier wallets
- Financial transactions
- Withdrawal requests
- Withdrawal history
- Notifications

Flyway automatically applies versioned database migrations during backend initialization.

The final database schema is V021 (21 versioned migrations). V018 adds customers and reporting, V019 readable IDs and staff management, V020 push transport, and V021 product photos and order updates. UUIDs remain internal identifiers.

Financial amounts are stored as integer values representing cents to avoid floating-point rounding errors.

## 9. Automated Testing

Final local verification (17 December 2026): all 228 automated tests passed and the Android debug APK built successfully.

| Test Category | Tests |
|---|---:|
| Unit and backend tests | 10 |
| PostgreSQL integration tests | 15 |
| Android JVM unit tests | 203 |
| Total | 228 |

Integration tests cover:

- Authentication
- Product management
- Order management
- Payment registration
- Wallet operations
- Notifications
- Courier order management
- Courier account lifecycle and staff management (within the integration suite)

The Android suite covers business rules, view models, navigation, CSV, reward limits, notification read state, timestamp formatting and financial timeline logic. Device UI checks were performed manually. FCM end-to-end delivery and final instrumentation tests are not established by these automated results.

### Run Unit Tests Locally

Windows PowerShell:

```powershell
cd backend
$env:DB_ENABLED = "false"
.\gradlew.bat test
```

Linux or macOS:

```bash
cd backend
DB_ENABLED=false ./gradlew test
```

The HTML test report is generated at:

```text
backend/build/reports/tests/test/index.html
```

Integration tests require a dedicated PostgreSQL test database named `orderflow_test`.

Never run integration tests against the primary application database. The CI workflow shows the isolated database setup and integration-test flags.

Android tests and debug build from the repository root (Windows):

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. Firebase configuration is optional for building and testing; in-app notifications do not depend on it. The current GitHub Actions workflow runs backend tests and Docker smoke tests, not Android tests.

## 10. CI Pipeline

GitHub Actions automatically runs the backend CI pipeline on pushes to the main branch and pull requests targeting main.

The workflow can also be triggered manually.

```mermaid
flowchart TD
    A["Git Push or Pull Request"] --> B["Backend Build"]
    B --> C["Unit Tests"]
    C --> D["PostgreSQL Integration Tests"]
    D --> E["Docker Image Build"]
    E --> F["Container Smoke Tests"]
```

The pipeline contains three sequential jobs:

### Backend CI

- Configure Java and Gradle.
- Build the backend.
- Run automated unit tests.
- Upload test reports.

### Backend Integration Tests

- Start a temporary PostgreSQL service.
- Initialize the test database.
- Apply Flyway migrations.
- Run integration tests.
- Upload integration test reports.

### Docker Image Build

- Build the backend Docker image.
- Start a temporary backend container.
- Verify the health endpoint.
- Verify the Prometheus metrics endpoint.
- Remove the temporary container.

If a required job fails, subsequent dependent jobs are skipped.

Pipeline failure handling was verified using an intentionally failing test in a separate Git branch.

The failing test was not merged into main.

The workflow currently implements continuous integration and automated container verification. Automated deployment to a remote production server is not configured.

## 11. Monitoring

Prometheus collects backend metrics every five seconds.

The OrderFlow Monitoring Dashboard includes:

- Backend availability
- Application uptime
- Total HTTP requests
- Server error rate
- HTTP requests per second
- Average response time
- HTTP requests by status
- JVM memory usage
- CPU usage
- JVM live threads

Access Prometheus:

http://localhost:9090

View monitored targets:

http://localhost:9090/targets

Example PromQL query:

```promql
up{job="orderflow-backend"}
```

Access the monitoring dashboard:

http://localhost:3000/d/orderflow-monitoring

Monitoring was verified by stopping the backend, detecting its unavailability, and restarting the application.

## 12. Centralized Logging

The project implements centralized logging using:

- Logback
- Grafana Alloy
- Loki
- Grafana

The backend generates structured JSON logs with the following severity levels:

- INFO
- WARN
- ERROR

Grafana Alloy collects backend container logs and forwards them to Loki.

Loki is configured to retain logs for seven days.

### Example LogQL Queries

All backend logs:

```logql
{job="orderflow-backend"}
```

Warning logs:

```logql
{job="orderflow-backend"} | json | __error__="" | level="WARN"
```

Error logs:

```logql
{job="orderflow-backend"} | json | __error__="" | level="ERROR"
```

Access the logging dashboard:

http://localhost:3000/d/orderflow-logging

The logging system was verified using successful requests, HTTP 404 responses, and intentionally generated HTTP 500 responses.

The temporary error-generation endpoint was removed after verification.

## 13. Security

The project implements several security measures:

- JWT-based authentication.
- Role-based authorization.
- PBKDF2 password hashing.
- Environment-based secret configuration.
- Database transaction management.
- Input validation.
- Non-root backend Docker container.
- Localhost-bound service ports.
- Restricted Grafana access.
- Structured application logging.

Passwords, JWT signing keys, and other confidential credentials must never be committed to the repository.

Local Firebase configuration, `.env`, `local.properties`, and `docker-compose.override.yml` must remain outside publication. Authenticated requests enforce account state and token version; Android stores session credentials using Android Keystore-backed encryption. Active-session renewal is online and does not rely on background polling.

The current Docker Compose configuration is intended for local development and academic demonstration.

Production deployment requires additional security hardening, HTTPS, backup policies, restricted infrastructure permissions, and operational configuration.

## 14. Project Status

### Completed

- Android-to-backend integration with Manager and Courier interfaces
- Owner and staff manager accounts, customers, readable IDs
- Product photos, CSV import/export, financial history and analytics
- Order item and reward editing before delivery starts; reward cap 20%
- Foreground automatic refresh, light/dark themes and Google Maps address links
- Optional Firebase transport and event-specific alerts (full device delivery not confirmed)

- Backend REST API
- Authentication and authorization
- PostgreSQL database integration
- Database migrations
- Product and order management
- Courier management
- Payment registration
- Wallet and withdrawal management
- Notification system
- Automated backend testing
- Docker containerization
- GitHub Actions CI pipeline
- Prometheus monitoring
- Grafana dashboards
- Centralized logging with Loki and Grafana Alloy

### Future Development

- Full offline operation and synchronization (deferred)
- Production deployment
- HTTPS configuration
- Further end-to-end Firebase delivery and Android instrumentation verification
- Automated alerting
- Additional security hardening
- Automated database backups
- External payment service integration

## 15. Academic Information

**Project:** OrderFlow

**Course:** Software Deployment and Maintenance (ESOF401)

**Project Topic:** From Code to Production

This project demonstrates software containerization, automated testing, continuous integration, monitoring, observability, and centralized logging. AI assistance was used during implementation, debugging, test preparation and documentation; the student reviewed and manually tested the application. Real account credentials and demonstration database contents must remain outside the repository.
