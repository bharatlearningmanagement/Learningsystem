# Exam Platform

Online proctored examination system.

## Modules
1. Login and Role Management
2. Exam Conduct (Student and Inspector)
3. Paper Checking (Evaluator)
4. Result and Certificate

## Structure
- services/  Spring Boot microservices
- frontend/  React application
- infra/     Docker files (added later)
- docs/      Documentation

## Local requirements
JDK 21, Maven, Node.js LTS, PostgreSQL 16

## Local databases
auth_db, exam_db, proctor_db, eval_db, result_db (user: app)
