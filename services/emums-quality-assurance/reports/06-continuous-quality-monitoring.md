# 06 — Continuous Quality Monitoring

- All 5 backend services expose `/actuator/health` with `liveness` and `readiness` probes (**all 5 returned HTTP 200 UP**).
- `/actuator/env` is locked down (**all 5 returned HTTP 401**).
- **Gap:** No centralized Prometheus/Grafana/alerting stack verified in this repo; recommended to add alert rules for HTTP 5xx rates, auth failure spikes, DB pool exhaustion, Redis/MinIO disconnects, and export job failures.
