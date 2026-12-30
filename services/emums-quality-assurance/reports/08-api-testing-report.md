# 08 — API Testing Report

**Live Gateway Smoke Tests (`http://localhost:8080`):**
- 11/11 unauthenticated protected routes returned **HTTP 401** (**PASS**).
- 2/2 invalid Bearer JWT requests (`/api/v1/exams`, `/api/v1/admissions`) returned **HTTP 401** (**PASS**).
- 5/5 service `/actuator/health` endpoints returned **HTTP 200 UP** (**PASS**).
- 5/5 service `/actuator/env` endpoints returned **HTTP 401** (**PASS**).
- Authenticated full CRUD contract suite across all 519 handlers: `NOT_EXECUTED` (requires isolated seeded test credentials).
