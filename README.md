# CareConnect AI — Patient Care Coordination

**Public demo:** https://pavansai-bethu.github.io/careconnect-ai/

An independent healthcare IT project by Pavan Sai Bethu for scheduling, provider availability and administrative follow-up, distinct from claims and billing. Uses fictional records only.

## Explore the application

Book, reschedule, cancel and complete appointments, manage care team slots and administrative tasks, generate a follow-up plan, simulate/synchronize Salesforce Cases, export CSV, view integration activity and reset the fictional workspace.

The GitHub Pages version runs entirely in the browser and remains clearly labeled as a simulation. The same frontend detects the local Spring Boot API, switches to persistent PostgreSQL state, and sends mutations via REST. No external calls occur in browser mode.

## Architecture

```
Responsive JavaScript frontend
       | REST/JSON (same origin)
Spring Boot 3 / Java 21
       | JDBC transactions     | OAuth + REST upsert
PostgreSQL                     Salesforce Developer Org
       |                       | optional OpenAI Responses API
appointments / tasks / events
```

Backend: transactional booking and status changes; database-enforced provider and patient booking conflict constraints; persistent follow-up tasks, activity and integration outcomes; Salesforce Case upsert with unique external ID, OAuth token acquisition and one renewal on 401; optional OpenAI administrative summary using only aggregate fictional counts. No clinical recommendations.

## Run locally

Install Java 21, Maven and PostgreSQL. Create a dedicated database `careconnect` and role with access to that database/schema. Set `DATABASE_USER`, `DATABASE_PASSWORD` and optionally `DATABASE_URL` (default JDBC URL `jdbc:postgresql://localhost:5432/careconnect`) via the environment. Run:

```sh
mvn spring-boot:run
```

Open http://127.0.0.1:8080/. The server binds to localhost and serves both the dashboard and API. Local-only demo — **do not expose publicly or upload real data**. State-changing requests require `X-CareConnect-Demo: 1` (a basic cross-origin guard, not authentication).

## API

| Method | Endpoint |
|---|---|
| GET | /api/health |
| GET | /api/workspace |
| GET | /api/patients, /api/providers |
| GET | /api/providers/{id}/availability?date=YYYY-MM-DD |
| GET | /api/appointments |
| POST | /api/appointments |
| PUT | /api/appointments/{id} |
| PATCH | /api/appointments/{id}/status |
| GET | /api/tasks |
| PATCH | /api/tasks/{id} |
| POST | /api/patients/{id}/plan |
| POST | /api/patients/{id}/salesforce |
| GET | /api/integrations |
| POST | /api/reset |

Booking request JSON: `{"patientId":"P-1001","providerId":"D1","date":"2027-01-04","time":"09:00","type":"Routine visit"}` (use a current or future weekday). Status: `{"status":"Completed"}` or `{"status":"Cancelled"}`.

## Optional integrations

[Salesforce Developer Org setup](salesforce-setup.md). Both projects share a Case external-ID field but have different identifiers. Set OAuth client credentials in the server's local environment only. Optional OpenAI: set `OPENAI_API_KEY` and `OPENAI_MODEL` (default gpt-4.1-mini); API usage may incur charges. No key is needed in simulation mode. The live integration configuration must be provided separately; no real external calls have been verified.

## Tests

```sh
node --test model.test.mjs
mvn verify
```

Six JavaScript model tests have passed. Maven includes mocked integration gateway tests and a Spring Boot/PostgreSQL REST workflow test; those require Java, Maven and PostgreSQL and were not executed in the original editing environment.

## Limits

Public dashboard is a simulation and not a hosted full-stack service. This is not a clinical, payer or compliance-certified platform. Production authentication, authorization, privacy review, encrypted storage, operational monitoring, FHIR conformance and secure backend hosting are future work. No real patient data or credentials belong in this project.
