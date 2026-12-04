# CareSlot — Clinical Scheduling and Advanced Data Structures

CareSlot is an MCA Advanced Data Structures capstone prototype for role-based clinic scheduling. The backend is pure Java 8 standard library code using `com.sun.net.httpserver`; it has no Maven/Gradle build or external Java dependencies. The React + Vite frontend is modular under `frontend/src/components` and `frontend/src/utils`.

## Run locally

### Backend

From `backend` in PowerShell, with a JDK 8+ on `PATH`:

```powershell
$sources = Get-ChildItem src\main\java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac -d out $sources
java -cp out app.scheduler.Main
```

The API listens on port `8080`, or on the `PORT` environment variable when provided. Its root URL returns API status and endpoint links; the React UI is served separately on port `5173`. Persistent state is written to `backend\data\careslot-store.json` when run from the backend directory. Set `CARESLOT_STORE` to use another file.

### Frontend

In another terminal:

```powershell
cd frontend
npm install
npm run dev
```

Open the Vite URL (normally `http://localhost:5173`). The default API URL is `http://localhost:8080/api`; set `VITE_API_URL` to the full deployed API base ending in `/api` before building or running Vite.

On Windows, `start-careslot.bat` defaults the backend to port `8080` and frontend to `5173`, unless `PORT` or `CARESLOT_FRONTEND_PORT` is set. It prefers Docker Compose on the default ports; otherwise, it detects Java/Javac and Node/npm from `JAVA_HOME` or `PATH`, installs frontend dependencies when absent, and compiles every Java source using a quoted CMD-generated argument file. Ensure the selected ports are free before starting. The VS Code **CareSlot: Start project** task uses the same default API port.

## Docker

Start the full stack from the repository root:

```powershell
docker compose up --build -d
docker compose down
```

Compose runs the Java 8 backend on port `8080`, the React static frontend on port `5173`, and persists backend JSON data in the `careslot-data` volume. The frontend image receives `VITE_API_URL=http://localhost:8080/api` at build time.

To run only the backend container:

```powershell
docker build -t careslot-api backend
docker run --rm -p 8080:8080 -e PORT=8080 -v careslot-data:/app/data careslot-api
```

For hosted deployments, build the frontend with `VITE_API_URL` set to the backend's public URL plus `/api`; local development defaults to `http://localhost:8080/api`.

## Demo accounts

| Role | Username | Password |
|---|---|---|
| Patient | `aarav` | `demo123` |
| Administrator | `admin` | `admin123` |
| Dr. Anaya Rao | `anaya` | `doctor123` |
| Dr. Kabir Mehta | `kabir` | `doctor123` |
| Dr. Mira Shah | `mira` | `doctor123` |

New public registrations create patient accounts. These demo credentials and JSON persistence are for classroom use, not production authentication or storage. The UI uses a white and navy medical theme and includes the subtle **Designed by Ayush** credit.

## Implemented feature suite

### Module 1 — Scheduling and core data structures

1. **Urgency waitlist and promotion:** `PriorityQueue<WaitlistEntry>` ranks `EMERGENCY`, `URGENT`, then `ROUTINE`, with registration-time FIFO ties. Cancellations free the `IntervalTree` range and promote the highest-ranked matching entry that fits; a patient notification is created.
2. **Atomic rescheduling and suggestions:** rescheduling validates against the target provider/date tree before replacing the old range. `/api/slots/suggest` returns the nearest available windows.
3. **Emergency override:** overlapping routine appointments are shifted to the next available time or placed on the urgent queue; patients are notified.
4. **Break and recurring blocks:** staff may insert locked date-specific or weekly break intervals. Conflicts with existing locked blocks are rejected.
5. **Service durations and sanitation:** canonical service durations are 15, 30, 45, and 60 minutes. Every booking occupies its service interval plus a five-minute sanitization buffer.

The interval tree is a treap augmented with subtree `maxEnd`, keyed by provider and date. `HashMap` indexes providers, calendars, appointments, and accounts. Half-open intervals permit back-to-back bookings without overlap.

### Module 2 — Clinical workflow and persistence

6. **Appointment state machine:** `BOOKED → CHECKED_IN → IN_CONSULTATION → COMPLETED`; cancellation and no-show transitions are validated and invalid transitions return HTTP 400.
7. **Prescriptions and follow-up:** providers can record diagnosis, medicines, and an optional 7/14/30-day follow-up. Patients can retrieve their visit summaries and book a recommended follow-up.
8. **Patient medical profile:** age, blood group, allergies, and emergency contact can be read/updated; authorized staff see the medical card alongside appointments.
9. **JSON persistence:** a small pure-Java JSON parser/writer persists accounts, appointments, blocks, waitlists, prescriptions, notifications, and audit events to `data/careslot-store.json`. It is atomically replaced on writes and loaded on startup; first run creates fictional seed data. If the store is unreadable or disk writes are unavailable, startup logs the issue and continues with in-memory seed data for that run.
10. **Audit and undo:** `ArrayDeque` keeps timestamped actions and actors. Administrators can inspect the log and undo the most recent cancellation or schedule block when the interval remains available.

### Module 3 — Frontend, visualization, and reporting

11. **Day timeline:** an 08:00–20:00 provider grid shows available, patient-owned, occupied, blocked, and emergency intervals; appointment buffers are represented.
12. **Live interval-tree inspector:** the drawer renders the backend tree hierarchy, interval bounds, and augmented `maxEnd`.
13. **Admin KPIs:** appointment totals, provider utilization, peak booking hours, waitlist size, cancellations, and no-shows.
14. **Appointment pass:** confirmation and appointment cards support printable passes and RFC 5545 `.ics` downloads.
15. **Search and notifications:** provider/specialty, service duration, time-of-day, and date filters; a polling notification bell displays unread badge counts and supports marking updates read.

## API reference

All endpoints are under `/api`. Except for health, providers, login, and registration, send `Authorization: Bearer <token>`.

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/health` | Health check |
| `POST` | `/login`, `/register`, `/logout` | Session and patient account management |
| `GET` | `/providers` | Provider list |
| `GET` | `/slots?providerId=&date=&duration=&from=&to=` | Available provider slots |
| `GET` | `/slots/suggest?providerId=&date=&duration=&near=` | Nearest available windows |
| `GET`, `POST` | `/appointments` | List visible bookings / book a slot |
| `DELETE` | `/appointments/{id}` | Cancel a booking and process promotion |
| `POST` | `/appointments/reschedule` | Atomic appointment reschedule |
| `PATCH` | `/appointments/status` | Lifecycle state transition and optional completion notes |
| `POST`, `GET` | `/waitlist` | Join or view the role-filtered waitlist |
| `POST` | `/admin/emergency-override` | Insert an urgent schedule interval and cascade shifts |
| `POST` | `/provider/breaks` | Add one-time or recurring blocks |
| `POST`, `GET` | `/prescriptions` | Create or view role-filtered prescriptions |
| `GET`, `PUT` | `/patients/profile` | Read/update a patient profile; staff can add `?appointmentId=` |
| `GET`, `PATCH` | `/notifications`, `/notifications/read` | List updates / mark one as read |
| `GET` | `/admin/analytics`, `/admin/audit` | Admin reporting and audit history |
| `POST` | `/admin/undo-last` | Undo most recent eligible cancellation/block |
| `GET` | `/debug/interval-tree?providerId=&date=` | Authorized augmented tree snapshot |
| `GET` | `/schedule?providerId=&date=` | Provider intervals for the timeline |

## Data-structure viva map

| Structure | Demonstration |
|---|---|
| Augmented interval treap | Overlap checks, removals, rescheduling, buffer/break/emergency conflicts, tree inspector |
| `PriorityQueue` | Slot ordering and urgency/FIFO waitlist promotion |
| `HashMap` | Accounts, sessions, appointments, provider calendars, profiles |
| `ArrayDeque` | Ordered audit history and undo selection |
| Sorted iteration | Deterministic appointment and provider listings |

All provider and sample patient data are fictional. The app is a capstone demonstration, not a medical record system.
