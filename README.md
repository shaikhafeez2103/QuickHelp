# Quick Help

A public-service assistance platform for citizens who need a person to help them navigate paperwork, stations or digital services. Citizens book appointments. Approved assistants take requests. Coordinators manage services, applications and support. Quick Help does not provide emergency services.

## Getting started

For a fresh clone, use the [portable setup](#portable-setup) below. The new application uses Spring Boot, session-based authentication and MySQL 8. See [QA results](QA.md) for test coverage and limitations.

**Upgrading from the previous QuickHelp application?** Start with an empty database and retain a backup of the previous database. The payment migration in this repository applies only to the first version of this rebuild. It does not convert the older application schema.

## Original Windows workspace only

Open this directory in VS Code and use the PowerShell terminal.

```powershell
pwsh -NoProfile -File .\Start-Local.ps1
```

Open [Quick Help](http://127.0.0.1:8198/). Choose **Log in → Create citizen account** or **Become an Assistant**. To choose a password for the pre-provisioned local administrator, run this once in the same Windows account.

```powershell
pwsh -NoProfile -File .\Start-Local.ps1 -SetAdminPassword
```

Sign in as **operator@quickhelp.local** with your chosen password. The launcher uses the original encrypted local credential to call the normal sign-in and password-change endpoints. Changing the password later in the browser invalidates the launcher's copy. Use separate browser profiles for different roles.

The launcher is specific to this workspace. It uses the private work directory two levels up, local Windows credential protection, a Java 21 target running on JDK 22, and a separate MySQL 8 instance on loopback port 33918. Keep the work directory private. No demo credentials are shipped.

## Portable setup

Install JDK 21+, Maven 3.9 and MySQL 8. Create an empty database named quickhelp and a dedicated user with SELECT, INSERT, UPDATE, DELETE, CREATE, REFERENCES and INDEX privileges on that schema. Keep clocks aligned. Appointment entry is in India time. In PowerShell 7:

```powershell
mvn clean test
mvn package
$env:DB_URL='jdbc:mysql://localhost:3306/quickhelp?sslMode=REQUIRED&connectionTimeZone=Asia/Kolkata'
$env:DB_USER='quickhelp'
$env:DB_PASSWORD=Read-Host 'Database password' -MaskInput
$env:ADMIN_EMAIL=Read-Host 'Initial admin email'
$env:ADMIN_PASSWORD=Read-Host 'Initial admin password, 14 to 72 ASCII characters' -MaskInput
java -jar target/quickhelp-1.0.jar
```

Open [localhost:8080](http://localhost:8080). Spring uses environment variables. The example file is a reference. First launch creates missing tables, seeds five categories only if the catalogue is empty and creates the configured administrator only if none exists. Set admin variables before exposing registration, verify the first login and remove the bootstrap secret from the host after setup.

## Try a booking

1. Assistant — register, complete the application and optionally add a JPEG or PNG portrait while pending. Never submit banking credentials or identity documents.
2. Admin — review Applications and approve or reject. Manage services controls fees, documents, instructions and availability. Users controls suspension. Complaints and Activity log support oversight.
3. Assistant — open Overview and select Go available. Hours are descriptive. The availability switch controls offers. Before acceptance the queue only shows service, reference, time, duration, amount and status.
4. Citizen — choose Book Assistance, category, service, date and time, hours and a public location. Check the estimated price and confirm. Two hours at ₹60 per hour cost ₹120.
5. Assistant — accept to access meeting details. Start up to 15 minutes before the appointment or during the scheduled period. Complete after providing help. One decline leaves a request open if another eligible offer remains.
6. Citizen — check Notifications, view history and leave one review after completion. Pending and accepted appointments can be cancelled. The scheduler checks every minute for unanswered requests past their start time and unstarted accepted visits past their end time.
7. Admin — record a completed booking's payment outcome and receipt reference. This only tracks external payments. Recorded earnings sum completed bookings currently marked paid. No gateway, card collection or money transfer is included.

## Implementation

| Location | Responsibility |
| --- | --- |
| src/main/resources/static | HTML, CSS, plain JavaScript hash routes, translations, local Lucide icons and original illustration |
| QuickHelp.java | Spring Boot, Spring Security, session validation, write guard and bootstrap |
| Accounts.java | BCrypt, role-aware accounts, applications, photo validation, notices, support and administration |
| Catalog.java | Spring Data JPA service catalogue and public aggregate ratings |
| Bookings.java | Transactional booking changes, scheduling, offers, payments and reviews |
| Data.java | Parameterised JDBC access, event and notification helpers |
| src/main/resources/schema.sql | Idempotent schema creation and constraints |

Java sources are under src/main/java/help. Accounts own citizen or helper profiles. A booking references a citizen, service and optional assigned helper. Offers link eligible helpers to pending bookings. Payments and reviews are unique per booking. Notifications and complaints belong to accounts. Events record transitions. Portraits are decoded, limited in size and re-encoded to PNG in MySQL. Only admins can retrieve them. Encrypt backups and test restoration. Review upgrades separately because table creation does not alter existing schemas.

## HTTP API

Prefix paths with /api. All writes use POST, a same-origin session cookie and the X-Quick header set to 1. Use JSON except for the multipart photo field named file. Do not enable permissive cross-origin access.

| Area | GET | POST |
| --- | --- | --- |
| Public and account | services, community, me | auth/register, auth/login, logout, profile, password |
| Citizen | bookings, bookings/{id} | citizen/bookings, citizen/review/{id}, bookings/{id}/cancel |
| Assistant | worker/offers, me | worker/apply, worker/photo, worker/available/{true or false}, bookings/{id}/{accept, reject, start or complete} |
| Shared | support, notices | support, notices/read |
| Admin | admin/people, admin/applications, admin/photo/{id}, admin/services, admin/complaints, admin/events, bookings | admin/services, admin/decision/{id}/{APPROVED, REJECTED, ENABLE or SUSPEND}, admin/complaints/{id}, admin/payment/{id}, bookings/{id}/cancel |

Dashboard counts use role-scoped responses. Notices poll every 30 seconds on visible tabs.

## Verification and deployment

See [QA.md](QA.md) for tests and limitations. Build a container with `docker build -t quickhelp .`. Docker runs the test suite during packaging. The final image runs Java 21 as a non-root user. Render can use render.yaml from the repository root. Provide managed MySQL separately, set the secret variables in the hosting dashboard and use a provider-verified JDBC URL with sslMode=VERIFY_IDENTITY and its CA trust chain. Configure HTTPS, HTTPS=true for cookies and a private database network. Verify /api/services, database persistence, TLS and session cookies after deployment.

Run one server until sessions and throttling have shared storage. Configure edge limits for requests, authentication and uploads. Public operation also needs privacy and security reviews, backup restoration tests, a retention policy, a real assistant vetting process, accessibility checks and load testing. Future work includes coordinated notifications, better translation coverage and an optional verified payment integration.

## Payment and notification update

For an existing original MySQL schema, run migrations/002-payment-void.sql **once**, before starting this version. Verify that the existing check constraint is payments_chk_1. Take a backup before upgrading a hosted database. Fresh installations use the new schema directly. Void bookings retain the original estimate for audit purposes. The UI shows zero due, and the payment state is VOID after cancellation, rejection or automatic expiry. Earlier PAID and REFUNDED records are preserved.

### Optional sandbox checkout

Use only a separate sandbox database. By default checkout is disabled. Set RAZORPAY_KEY_ID to a test-mode key beginning with rzp_test_ and RAZORPAY_KEY_SECRET on the server. Live keys are deliberately unsupported. Sign in as the booking owner, select a completed unpaid booking and choose Test checkout. Open the returned hosted link in a new tab. After a test payment, return to the booking and select Check test payment. The authenticated POST /api/citizen/checkout/{id} endpoint creates or checks one link for that booking. The backend retrieves payment status directly from Razorpay and checks the stored link ID, booking reference, currency, expected amount and amount paid before marking it paid. A browser redirect cannot settle a payment. Sandbox payments contribute to the sandbox dashboard. Do not mix test and real accounts.

Admin status edits are disabled once a provider link is attached. There is no automatic webhook, expired-link replacement, real-money refund or settlement reconciliation. Review abandoned links at the provider. Use the original manual tracking mode on the main database.

### Optional alerts

Keep keys in server-side configuration only. The example file lists every variable. These alerts supplement in-app messages. Use verified, consenting test recipients only. For email configure RESEND_API_KEY, ALERT_FROM and ALERT_EMAIL_ALLOWLIST. For text configure TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, TWILIO_FROM and ALERT_SMS_ALLOWLIST. Allowlist entries are exact comma-separated values without spaces. SMS numbers require a leading plus and country code. No outbound delivery is enabled without both a configured channel and an approved recipient.

Open Profile and opt in. GET and POST /api/alerts read and update preferences. Only notices created after the preference change are eligible. Phone changes turn off SMS. A scheduled worker checks for new notices every 30 seconds. Only a generic sign-in reminder is sent. The deliveries table records QUEUED, ACCEPTED, SKIPPED or FAILED. Provider acceptance does not prove receipt. No automatic retries are made to avoid duplicate sends. Check errors and operator configuration before enabling paid traffic.

### Hosting checklist

Use the Dockerfile and render.yaml with a new Render web service and a separately provisioned managed MySQL database. Deploy the current main branch using a separate database for this rebuild. Store optional keys only in the host secret settings. Verify HTTPS, private database connectivity, service health, sign-in and receipt handling with test credentials before inviting users.
