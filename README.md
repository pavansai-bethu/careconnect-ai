# CareConnect AI — Patient Care Coordination

**Live portfolio demo:** https://pavansai-bethu.github.io/careconnect-ai/

A separate healthcare IT portfolio project by Pavan Sai Bethu, focused on patient scheduling, provider availability and follow-up coordination rather than claims or billing.

## Try the public demo

1. Open **Book appointment**, choose a fictional patient and provider, then select an available weekday time.
2. Reschedule or cancel a scheduled visit; the freed slot becomes available again.
3. Complete a visit to create an administrative follow-up task; mark tasks complete in Follow-up tasks.
4. Generate a rule-based administrative follow-up plan or simulate a Salesforce case.
5. Export fictional appointment records to CSV; reset the demo from Overview.

The static demo uses HTML/CSS/JavaScript modules; all state is in memory and resets on refresh. AI and Salesforce are explicitly simulated; there are no external API calls or credentials. No real patient records should be provided. This is not clinical software, not a medical recommendation engine, and not compliance-certified.

## Architecture and local backend

The repository includes a separate **Java 21 / Spring Boot / PostgreSQL** REST API starter with persistent appointments, database-enforced provider and patient booking conflicts, and synthetic patient/provider seed data. The public static frontend is not wired to this backend. Angular migration, actual OpenAI and Salesforce REST integrations, FHIR integration and secure backend hosting are follow-on work, not features of the current deployed demo.

Run the backend locally with Java 21, Maven and a PostgreSQL database named `careconnect`. Create a dedicated database role, grant it schema access and set `DATABASE_USER`, `DATABASE_PASSWORD`, and optionally `DATABASE_URL` (JDBC URL). No secrets belong in Git. Run `mvn spring-boot:run`. The starter binds to localhost only. Backend source is provided but has not been built or run in this environment.

| Method | Endpoint |
|---|---|
| GET | /api/health |
| GET | /api/patients |
| GET | /api/providers |
| GET | /api/providers/{id}/availability?date=YYYY-MM-DD |
| GET | /api/appointments |
| POST | /api/appointments |
| PUT | /api/appointments/{id} |
| PATCH | /api/appointments/{id}/status |

Booking JSON: `{"patientId":"P-1001","providerId":"D1","date":"2027-01-04","time":"09:00","type":"Routine visit"}` (use a current or future weekday). Status JSON: `{"status":"Completed"}` or `{"status":"Cancelled"}`.

## Local frontend and testing

Run `python -m http.server 8000` from the repository root, then open http://localhost:8000. Run `node --test model.test.mjs` using Node.js 22+.

## Integration design

- Salesforce Service Cloud: a future backend adapter can map synthetic coordination records to Cases with an external ID for idempotency, assignment rules and dedicated permission sets. The frontend demonstration generates simulated case IDs only.
- AI: a future server-side adapter can send only fictional appointment/task counts and administrative context to an AI service, returning a suggestion for human review. Never embed an API key in a browser.
- FHIR: a future adapter can map appointments to FHIR Appointment and patient/provider references; the current demo uses its own simplified model.
- Production requirements include authentication, authorization, audited access, secure secrets, data minimization, privacy review and independent validation. Do not deploy the starter backend publicly as-is.
