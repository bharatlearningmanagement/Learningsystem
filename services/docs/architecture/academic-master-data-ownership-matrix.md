# Academic Master Data Ownership Matrix

| Master Entity | Authoritative Owner Service | Database / Schema | Authoritative API | Stored in `admission_db`? | Validation Strategy |
| --- | --- | --- | --- | --- | --- |
| University | `exam-management` | `exam_db.exam_management.universities` | `GET /api/v1/academic/universities` | `university_id` UUID ref only | Validated via `AcademicMasterClient` |
| Department | `role-management` / `exam-management` | `role_db.role_management.academic_departments` | `GET /api/v1/departments` | `department_id` UUID ref only | Must belong to `university_id` |
| Degree | `exam-management` | `exam_db.exam_management.degrees` | `GET /api/v1/academic/degrees` | `degree_id` UUID ref only | Active check via API |
| Programme | `exam-management` | `exam_db.exam_management.programmes` | `GET /api/v1/academic/programmes` | `programme_id` UUID ref only | University offering check |
| Specialisation | `exam-management` | `exam_db.exam_management.specialisations` | `GET /api/v1/academic/specialisations` | `specialisation_id` UUID ref only | Optional programme relation |
| Academic Session | `exam-management` | `exam_db.exam_management.academic_sessions` | `GET /api/v1/academic/sessions` | `academic_session_id` UUID ref only | Active session check |

**Rule:** `admission-management` contains **zero duplicate academic master tables** and **zero cross-database foreign keys**.
