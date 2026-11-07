# Quick Help — Accessible Full-Stack Citizen Assistance & Service Booking Platform

**Tagline:** *"Helping You Access Public Services, Easily."*

[![Java](https://img.shields.io/badge/Java-22-007396?logo=openjdk)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3.4-6DB33F?logo=springboot)](https://spring.io/projects/spring-boot)
[![Spring Security](https://img.shields.io/badge/Spring_Security-JWT_%2B_BCrypt-6DB33F?logo=springsecurity)](https://spring.io/projects/spring-security)
[![Accessibility](https://img.shields.io/badge/Accessibility-Senior_Citizen_First-0D9488)](#)

**Quick Help** is an accessible, production-grade full-stack web application designed to help elderly citizens, uneducated citizens, and people unfamiliar with digital workflows access everyday public services (Government forms, Railway guidance, Banking paperwork, Digital portals, and General civic assistance) with the support of Admin-verified human assistants at an affordable suggested rate of **₹60 per hour**.

---

## 1. Project Overview & Problem Statement

Many elderly and non-digital citizens struggle with:
- Filling out complex government application forms and pension life certificates.
- Navigating railway stations, identifying coaches/platforms, and boarding trains safely.
- Completing bank deposit/withdrawal slips, KYC paperwork, and understanding receipts.
- Uploading documents and submitting online applications on digital portals.

Quick Help bridges this divide by connecting citizens with vetted, compassionate human assistants who meet them at designated public service locations at scheduled times.

---

## 2. Core Features by Role

### Citizen Portal (`ROLE_CITIZEN`)
- Register, login, logout, update personal profile, upload profile photo, and change password.
- Browse all 5 public service categories with covered sub-services and mandatory safety guidelines.
- **7-Step Service Booking Wizard** with live hourly cost calculation (`1 hr = ₹60`, `2 hrs = ₹120`, `3 hrs = ₹180`), date/time validation, double-booking prevention, and optional preferred assistant selection.
- Real-time booking status tracking with a **4-Stage Progress Timeline** (`Booking Created` → `Assistant Accepted` → `Service Started` → `Service Completed`).
- Cancel eligible bookings (`PENDING` or `ACCEPTED` statuses).
- Submit **1–5 Star Reviews & Formal Complaints** for completed services (with duplicate review prevention).
- In-app **Notification Center** with unread badge and mark-as-read functionality.
- **Senior Accessibility Controls**: One-click font-size scaling (`A` / `A+` / `A++`), high-contrast Navy/Blue/Teal palette, keyboard navigation focus rings, and clear language.

### Assistant Workspace (`ROLE_ASSISTANT`)
- Register and submit/update an Assistant Application (Skills, Experience, Spoken Languages, Availability Schedule, Profile Photo, and Private Identity Document upload).
- **Admin Verification Gate**: Assistants in `PENDING` or `REJECTED` status are strictly blocked from accepting citizen bookings until approved by an Administrator.
- View incoming citizen booking requests and **Accept** or **Reject** (with automatic overlapping schedule conflict detection).
- Execute assigned bookings (**Start Service** → `IN_PROGRESS`, **Complete Service** → `COMPLETED`).
- View completed service history, real-time **Earnings Summary** (`₹60/hour`), and toggle live availability.

### Admin Panel (`ROLE_ADMIN`)
- Server-side protected Admin APIs (`/api/admin/**` strictly restricted to `ROLE_ADMIN`).
- Real-time database KPI dashboard with visual **Service Category Distribution** and **Booking Status Distribution** charts.
- Approve or reject Assistant Applications (`PENDING` → `APPROVED` / `REJECTED`) with automated notifications.
- Manage Citizens and Assistants, including immediate **Account Suspension / Reactivation**.
- Create/edit Service Categories and update the platform-wide hourly service rate (`₹60/hour`).
- Monitor all platform bookings, payment tracking records, citizen reviews, complaint resolutions, and security `ActivityLog` audit trails.

---

## 3. Technology Stack

| Layer | Technology |
| :--- | :--- |
| **Frontend** | HTML5, CSS3 (Custom Accessible Design System), Vanilla JavaScript (ES6+), Bootstrap 5.3, Bootstrap Icons |
| **Backend** | Java 22, Spring Boot 3.3.4, Spring Web, Spring Security 6, Spring Data JPA, Jakarta Bean Validation |
| **Authentication** | Stateless JWT (`io.jsonwebtoken:jjwt 0.12.5` HMAC-SHA256) + `BCryptPasswordEncoder` |
| **File Security** | Apache Tika (`2.9.2`) magic-byte content inspection + UUID filename generation |
| **Database** | MySQL 8.x (`mysql` profile) / H2 In-Memory MySQL-compatibility mode (`h2` default local/test profile) |
| **Build & QA** | Apache Maven 3.9+, JUnit 5, Spring Boot Test, Spring Security Test, MockMvc |

---

## 4. System Architecture

```text
quick-help/
├── src/main/java/com/quickhelp/
│   ├── config/          # DataInitializer (seeds 5 categories, demo accounts & sample bookings)
│   ├── controller/      # 9 REST Controllers (Auth, Services, Bookings, Assistants, Payments, Reviews, Notifications, Admin, Files)
│   ├── dto/             # Request/Response DTOs with Jakarta Validation annotations
│   ├── entity/          # 9 JPA Entities + 5 Enums (User, CitizenProfile, AssistantProfile, ServiceCategory, Booking, Payment, Review, Notification, ActivityLog)
│   ├── exception/       # ApiException & GlobalExceptionHandler (structured JSON error responses)
│   ├── repository/      # 9 Spring Data JPA Repositories with indexed queries
│   ├── security/        # SecurityConfig, JwtTokenProvider, JwtAuthenticationFilter, CustomUserDetailsService
│   └── service/         # Business logic, conflict detection, IDOR checks, file magic-byte validation
├── src/main/resources/
│   ├── static/          # index.html, css/styles.css, js/app.js
│   ├── application.properties
│   ├── application-h2.properties
│   └── application-mysql.properties
├── src/test/java/com/quickhelp/
│   └── QuickHelpIntegrationTest.java  # End-to-end JUnit 5 + MockMvc security & workflow test suite
├── schema.sql           # Production MySQL DDL schema
├── Dockerfile           # Multi-stage Docker build (Eclipse Temurin 22)
├── render.yaml          # Render cloud blueprint configuration
└── .env.example         # Environment variable template (placeholders only)
```

---

## 5. Database Configuration

Quick Help supports two database profiles configured in [`src/main/resources/application.properties`](src/main/resources/application.properties):

1. **Zero-Config H2 Mode (`SPRING_PROFILES_ACTIVE=h2` — Default for Local Evaluation & Automated Tests)**:
   - Uses an in-memory H2 database in MySQL compatibility mode (`jdbc:h2:mem:quickhelp_db;MODE=MySQL`).
   - Automatically seeds the 5 core service categories, demo users, bookings, payments, and reviews on startup.
2. **Production MySQL Mode (`SPRING_PROFILES_ACTIVE=mysql`)**:
   - Connects to MySQL 8.x using `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`.
   - Full MySQL table definitions, foreign keys, and indexes are provided in [`schema.sql`](schema.sql).

---

## 6. Authentication & Security Architecture

- **Password Hashing**: Passwords are hashed using `BCryptPasswordEncoder` (`$2a$`) and marked `@JsonIgnore` on [`User`](src/main/java/com/quickhelp/entity/User.java) so hashes are never serialized.
- **Admin Privilege Protection**: Public registration with `role: "ADMIN"` is strictly rejected server-side with `403 Forbidden`. All `/api/admin/**` endpoints require `ROLE_ADMIN`.
- **IDOR & Ownership Enforcement**: Citizens can only view, cancel, or review their own bookings. Assistants can only view open pending requests or bookings assigned to them, and can only start/complete bookings assigned to them.
- **Mid-Session Suspension Check**: [`JwtAuthenticationFilter`](src/main/java/com/quickhelp/security/JwtAuthenticationFilter.java) verifies `!user.isSuspended()` on every request, immediately revoking access for suspended accounts.
- **Secure File Uploads**: [`FileStorageService`](src/main/java/com/quickhelp/service/FileStorageService.java) enforces a 5 MB limit, extension allowlist, Apache Tika magic-byte content verification (blocking disguised scripts/executables), UUID filenames, and path traversal prevention.
- **Citizen Banking Protection**: Banking Assistance explicitly prohibits assistants from ever asking for or collecting ATM PINs, OTPs, UPI PINs, or banking passwords.

---

## 7. Demo Accounts (For Local Evaluation Only)

> ⚠️ **SECURITY WARNING**: The demo credentials below are seeded by [`DataInitializer`](src/main/java/com/quickhelp/config/DataInitializer.java) for local evaluation and testing only. In production deployments, always set strong custom values for `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD`, `APP_JWT_SECRET`, and `SPRING_DATASOURCE_PASSWORD` via environment variables.

| Role | Full Name | Email | Password | Status / Notes |
| :--- | :--- | :--- | :--- | :--- |
| **Admin** | Quick Help Administrator | `admin@quickhelp.in` | `Admin@123` | Full platform administration |
| **Citizen** | Shri Ramesh Sharma | `ramesh.sharma@quickhelp.in` | `Citizen@123` | Senior citizen (69 yrs) |
| **Citizen** | Smt. Kamala Devi | `kamala.devi@quickhelp.in` | `Citizen@123` | Senior citizen (73 yrs) |
| **Assistant** | Ananya Verma | `ananya.verma@quickhelp.in` | `Assistant@123` | `APPROVED` (5.0★) — can accept bookings |
| **Assistant** | Vikram Singh | `vikram.singh@quickhelp.in` | `Assistant@123` | `APPROVED` (4.8★) — railway & civic helper |
| **Assistant** | Priya Nair | `priya.nair@quickhelp.in` | `Assistant@123` | `PENDING` — test Admin approval workflow |

---

## 8. Local Installation & Maven Commands

### Prerequisites
- **Java JDK 22** (or JDK 17+)
- **Apache Maven 3.9+**
- **MySQL 8.x** (optional for local run; required for `mysql` profile)

### Clone & Run Locally
```bash
git clone https://github.com/shaikhafeez2103/QuickHelp.git
cd QuickHelp
```

#### Run Automated Tests & Package JAR
```bash
mvn clean test package
```
*(On Windows with the included helper script: `.\run_maven.bat clean test package`)*

#### Start the Application
```bash
mvn spring-boot:run
```
Or run the executable JAR:
```bash
java -jar target/quick-help-1.0.0.jar
```
Open **`http://localhost:8080`** in your browser.

---

## 9. Environment Variables

Copy [`.env.example`](.env.example) to `.env` or configure the following variables in your deployment environment:

| Variable | Description | Default (Local Dev) |
| :--- | :--- | :--- |
| `PORT` | HTTP server port | `8080` |
| `SPRING_PROFILES_ACTIVE` | Active profile (`h2` or `mysql`) | `h2` |
| `SPRING_DATASOURCE_URL` | JDBC URL for MySQL | `jdbc:mysql://localhost:3306/quickhelp_db?...` |
| `SPRING_DATASOURCE_USERNAME` | Database username | `root` |
| `SPRING_DATASOURCE_PASSWORD` | Database password | *(empty)* |
| `APP_JWT_SECRET` | HMAC-SHA256 signing key ($\ge 32$ chars) | *(local fallback key)* |
| `APP_JWT_EXPIRATION_MS` | JWT validity duration in ms | `86400000` (24 hours) |
| `APP_ADMIN_EMAIL` | Provisioned Admin email | `admin@quickhelp.in` |
| `APP_ADMIN_PASSWORD` | Provisioned Admin password | *(local demo fallback)* |
| `APP_DEFAULT_HOURLY_RATE` | Default hourly service charge (INR) | `60.00` |
| `APP_UPLOAD_DIR` | Directory for uploaded files | `uploads` |

---

## 10. REST API Overview

| Module | Endpoint | Method | Access | Description |
| :--- | :--- | :--- | :--- | :--- |
| **Auth** | `/api/auth/register` | `POST` | Public | Register Citizen or Assistant (`ADMIN` blocked) |
| **Auth** | `/api/auth/login` | `POST` | Public | Authenticate and obtain JWT token |
| **Auth** | `/api/auth/profile` | `GET`/`PUT` | Authenticated | View or update current user profile |
| **Auth** | `/api/auth/change-password` | `PUT` | Authenticated | Change account password |
| **Services** | `/api/services` | `GET` | Public | List active service categories (`₹60/hr`) |
| **Services** | `/api/services/{id}` | `GET` | Public | Get service category details |
| **Bookings** | `/api/bookings` | `POST` | `CITIZEN` | Create booking with conflict & date validation |
| **Bookings** | `/api/bookings/citizen` | `GET` | `CITIZEN` | List citizen's bookings |
| **Bookings** | `/api/bookings/assistant` | `GET` | `ASSISTANT` | List assigned & open pending bookings |
| **Bookings** | `/api/bookings/{id}` | `GET` | Owner / Admin | View booking details & timeline (IDOR protected) |
| **Bookings** | `/api/bookings/{id}/accept` | `PUT` | `ASSISTANT` (Approved) | Accept pending booking |
| **Bookings** | `/api/bookings/{id}/reject` | `PUT` | `ASSISTANT` (Approved) | Decline pending booking |
| **Bookings** | `/api/bookings/{id}/start` | `PUT` | Assigned `ASSISTANT` | Start service (`IN_PROGRESS`) |
| **Bookings** | `/api/bookings/{id}/complete` | `PUT` | Assigned `ASSISTANT` | Complete service (`COMPLETED` & `PAID`) |
| **Bookings** | `/api/bookings/{id}/cancel` | `PUT` | Owner `CITIZEN` / `ADMIN` | Cancel `PENDING` or `ACCEPTED` booking |
| **Assistants** | `/api/assistants/approved` | `GET` | Public | List approved, available assistants |
| **Assistants** | `/api/assistants/apply` | `POST` | Authenticated | Submit/update assistant application |
| **Assistants** | `/api/assistants/application-status` | `GET` | Authenticated | View own assistant verification status |
| **Assistants** | `/api/assistants/availability` | `PUT` | `ASSISTANT` | Toggle availability & update schedule |
| **Payments** | `/api/payments/booking/{bookingId}` | `GET`/`POST` | Owner / Admin | View or update booking payment tracking |
| **Reviews** | `/api/reviews` | `POST` | `CITIZEN` | Submit 1–5 star review on completed booking |
| **Reviews** | `/api/reviews/my` | `GET` | Authenticated | View own submitted/received reviews |
| **Reviews** | `/api/reviews/public` | `GET` | Public | List public testimonials |
| **Notifications** | `/api/notifications` | `GET` | Authenticated | List user notifications & unread count |
| **Notifications** | `/api/notifications/{id}/read` | `PUT` | Owner | Mark notification as read |
| **Files** | `/api/files/upload-photo` | `POST` | Authenticated | Upload validated profile image |
| **Files** | `/api/files/upload-document` | `POST` | Authenticated | Upload private verification document |
| **Admin** | `/api/admin/**` | `GET`/`POST`/`PUT` | `ADMIN` | Dashboard stats, user suspension, assistant approval, service pricing, complaints, activity logs |

---

## 11. Testing Instructions

Run the complete automated integration test suite ([`QuickHelpIntegrationTest.java`](src/test/java/com/quickhelp/QuickHelpIntegrationTest.java)):
```bash
mvn test
```
All 7 comprehensive integration test suites verify registration, BCrypt password hashing, Admin spoofing prevention, JWT signature validation, RBAC enforcement, unapproved assistant restrictions, Admin assistant approvals, booking lifecycle transitions, ₹60/hr pricing, double-booking and schedule conflict prevention, IDOR protection, review restrictions, complaint resolution, user suspension, and Apache Tika file upload security.

---

## 12. Deployment Instructions (Docker & Render)

### Option A: Deploy on Render (Blueprint / Web Service)
1. Push this repository to GitHub (`https://github.com/shaikhafeez2103/QuickHelp`).
2. Sign in to [Render](https://render.com/) and click **New + → Blueprint** (or **New + → Web Service**).
3. Connect the `shaikhafeez2103/QuickHelp` repository. Render will automatically detect [`render.yaml`](render.yaml) and [`Dockerfile`](Dockerfile).
4. Set your environment variables in the Render dashboard (`SPRING_PROFILES_ACTIVE=mysql` along with your managed MySQL database credentials, or `SPRING_PROFILES_ACTIVE=h2` for an instant self-contained cloud demo).

### Option B: Run with Docker
```bash
docker build -t quick-help:1.0.0 .
docker run -p 8080:8080 -e SPRING_PROFILES_ACTIVE=h2 quick-help:1.0.0
```

---

## 13. Application Screenshots

> *Placeholders for UI screenshots — replace with live captures from `http://localhost:8080` if desired:*
- **Public Landing Page & Senior Accessibility Controls**: `docs/screenshots/landing-page.png` *(Placeholder)*
- **Split-Screen Login & 1-Click Demo Credentials**: `docs/screenshots/login-split-screen.png` *(Placeholder)*
- **Citizen Dashboard & 7-Step Service Booking Wizard**: `docs/screenshots/citizen-booking-wizard.png` *(Placeholder)*
- **Assistant Workspace & Request Queue**: `docs/screenshots/assistant-dashboard.png` *(Placeholder)*
- **Admin Dashboard, Analytics Charts & Assistant Approvals**: `docs/screenshots/admin-dashboard.png` *(Placeholder)*

---

## 14. Known Limitations

- **Payment Processing**: Payment tracking (`PENDING`, `PAID`, `FAILED`, `REFUNDED`) and transaction reference generation are implemented in the database. Live third-party payment gateway checkout (e.g., Razorpay live mode) is not enabled by default so no merchant keys are required.
- **Email/SMS Delivery**: All 8 booking and application lifecycle notifications are stored in the database and displayed in the in-app Notification Center. External SMTP email/SMS delivery is not configured by default.
- **Railway Schedules**: By design, Railway Assistance provides on-station platform/coach guidance and never fabricates live train running schedules.
