# EMUMS Autonomous Two-Agent Review & Fix Pipeline

This directory documents the two separate self-driven agents configured to audit and remediate the EMUMS codebase every **3 hours** (`CRON_TZ=Asia/Kolkata 0 */3 * * *`) until disabled/stopped.

## Agents

| Agent | Name | Purpose | Writes Source Code? | Output Report |
| --- | --- | --- | --- | --- |
| **Agent 1** | `emums-code-reviewer` | Principal Code Reviewer, Security Auditor & QA Architect. Runs tests, triggers live health/security smoke checks, scans for loose endpoints & tenant/RBAC gaps. | **No** (reports only) | `emums-quality-assurance/reports/auto-review-latest.md` |
| **Agent 2** | `emums-remediation-engineer` | Remediation & Regression Engineer. Reads Agent 1's report, implements safe targeted fixes + regression tests, verifies builds/tests, updates defect register. | **Yes** (safe fixes only) | `emums-quality-assurance/reports/auto-fix-latest.md` |

## Safety Guardrails (Hard Rules)

Both agents are strictly prohibited from:
- Running destructive DB migrations or deleting existing records
- Rewriting already-applied Flyway migrations
- Disabling authentication, RBAC, tenant isolation, or actuator lockouts
- Rotating or guessing production secrets/encryption keys
- Deleting failing tests or suppressing exceptions to fake a green build
- Fabricating test results for unexecuted checks

Anything requiring those actions is isolated under **`NEEDS_HUMAN_APPROVAL`** in the reports for manual review.

## Schedule Control

- **Automation Display Name:** `EMUMS Autonomous Review & Fix Pipeline`
- **Cadence:** Every 3 hours (`CRON_TZ=Asia/Kolkata 0 */3 * * *`)
- **Start / Stop:** Toggle **Enable / Disable** directly in the Antigravity **Automations** dashboard (new automations start **DISABLED** by default).
