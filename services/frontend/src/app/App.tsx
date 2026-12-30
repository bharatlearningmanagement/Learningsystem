import { Suspense, lazy, type ReactNode } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import LoginPage from "../modules/auth/LoginPage";
import ProtectedRoute from "./ProtectedRoute";
import RootRedirect from "./RootRedirect";
import ForbiddenPage from "../modules/common/ForbiddenPage";
import NotFoundPage from "../modules/common/NotFoundPage";
import StudentShell from "../modules/student/StudentShell";
import ManagementShell from "../modules/common/ManagementShell";

const ExamAssignmentDashboard = lazy(() => import("../modules/common/ExamAssignmentDashboard"));
const ExamManagementDashboard = lazy(() => import("../modules/common/ExamManagementDashboard"));
const QuestionBankPage = lazy(() => import("../modules/common/QuestionBankPage"));
const DepartmentsPage = lazy(() => import("../modules/common/DepartmentsPage"));
const UniversityMasterPage = lazy(() => import("../modules/common/UniversityMasterPage"));
const AcademicMastersPage = lazy(() => import("../modules/common/AcademicMastersPage"));
const AcademicStructurePage = lazy(() => import("../modules/common/AcademicStructurePage"));
const SubjectsPage = lazy(() => import("../modules/common/SubjectsPage"));
const StudentEnrolmentsPage = lazy(() => import("../modules/common/StudentEnrolmentsPage"));
const AssessmentSchemesPage = lazy(() => import("../modules/common/AssessmentSchemesPage"));
const DescriptiveQuestionsPage = lazy(() => import("../modules/common/DescriptiveQuestionsPage"));
const ApprovalWorkflowsPage = lazy(() => import("../modules/common/ApprovalWorkflowsPage"));
const ApprovalDetailPage = lazy(() => import("../modules/common/ApprovalDetailPage"));
const DepartmentFormPage = lazy(() => import("../modules/common/DepartmentFormPage"));
const UserManagementPage = lazy(() => import("../modules/common/UserManagementPage"));
const UserCreatePage = lazy(() => import("../modules/common/UserCreatePage"));
const RoleCreatePage = lazy(() => import("../modules/common/RoleCreatePage"));
const ProfilePage = lazy(() => import("../modules/common/ProfilePage"));
const RoleDashboardPage = lazy(() => import("../modules/common/RoleDashboardPage"));
const PlatformAdminPage = lazy(() => import("../modules/common/PlatformAdminPage"));
const MultiUniversityAdminPage = lazy(() => import("../modules/common/MultiUniversityAdminPage"));
const TenantRbacPage = lazy(() => import("../modules/common/TenantRbacPage"));
const AdmissionsPage = lazy(() => import("../modules/common/AdmissionsPage"));
const QuestionPaperBlueprintPage = lazy(() => import("../modules/common/QuestionPaperBlueprintPage"));
const LmsPanelPage = lazy(() => import("../modules/lms/LmsPanelPage"));
const ShowcasePage = lazy(() => import("../modules/showcase/ShowcasePage"));

function withSuspense(node: ReactNode) {
  return <Suspense fallback={null}>{node}</Suspense>;
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<RootRedirect />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/showcase" element={withSuspense(<ShowcasePage />)} />

      <Route element={<ProtectedRoute allow={["STUDENT"]} />}>
        <Route path="/student/*" element={<StudentShell />} />
      </Route>
      <Route element={<ProtectedRoute allow={["DEPARTMENT", "DEPARTMENT_ADMIN", "FACULTY"]} />}>
       <Route element={<ManagementShell />}>
         <Route path="/department/dashboard" element={withSuspense(<RoleDashboardPage />)} />
         <Route path="/department/lms" element={withSuspense(<LmsPanelPage />)} />
         <Route path="/department/admissions" element={withSuspense(<AdmissionsPage />)} />
         <Route path="/department/question-bank" element={withSuspense(<QuestionBankPage />)} />
         <Route path="/department/departments" element={withSuspense(<DepartmentsPage />)} />
         <Route path="/department/approvals" element={withSuspense(<ApprovalWorkflowsPage />)} />
         <Route path="/department/approvals/:id" element={withSuspense(<ApprovalDetailPage />)} />
         <Route path="/department/profile" element={withSuspense(<ProfilePage />)} />
         <Route path="/department/*" element={withSuspense(<ExamAssignmentDashboard />)} />
       </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["CONSULTANT"]} />}>
       <Route element={<ManagementShell />}>
         <Route path="/consultant/admissions" element={withSuspense(<AdmissionsPage />)} />
         <Route path="/consultant/profile" element={withSuspense(<ProfilePage />)} />
         <Route path="/consultant/*" element={withSuspense(<ExamAssignmentDashboard />)} />
       </Route>
      </Route>
       <Route element={<ProtectedRoute allow={["TEAMLEADER"]} />}>
       <Route element={<ManagementShell />}>
         <Route path="/teamleader/admissions" element={withSuspense(<AdmissionsPage />)} />
         <Route path="/teamleader/profile" element={withSuspense(<ProfilePage />)} />
         <Route path="/teamleader/*" element={withSuspense(<ExamAssignmentDashboard />)} />
       </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["VENDOR"]} />}>
       <Route element={<ManagementShell />}>
         <Route path="/vendor/admissions" element={withSuspense(<AdmissionsPage />)} />
         <Route path="/vendor/profile" element={withSuspense(<ProfilePage />)} />
         <Route path="/vendor/*" element={<Navigate to="/vendor/admissions" replace />} />
       </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/platform/*" element={withSuspense(<PlatformAdminPage />)} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/multi-university/*" element={withSuspense(<MultiUniversityAdminPage />)} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "ADMIN", "UNIVERSITY_ADMIN", "EXAM_CONTROLLER", "EVALUATOR", "INVIGILATOR", "EXAMINER", "PROCTOR"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/profile" element={withSuspense(<ProfilePage />)} />
          <Route path="/admin/dashboard" element={withSuspense(<RoleDashboardPage />)} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "ADMIN", "EXAM_CONTROLLER", "EVALUATOR", "INVIGILATOR", "EXAMINER", "PROCTOR"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/*" element={withSuspense(<ExamManagementDashboard />)} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "ADMIN", "EXAM_CONTROLLER", "EXAMINER", "EVALUATOR"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/lms" element={withSuspense(<LmsPanelPage />)} />
          <Route path="/admin/question-bank" element={withSuspense(<QuestionBankPage />)} />
          <Route path="/admin/blueprints" element={withSuspense(<QuestionPaperBlueprintPage />)} />
          <Route path="/admin/descriptive-questions" element={withSuspense(<DescriptiveQuestionsPage />)} />
          <Route path="/admin/approvals" element={withSuspense(<ApprovalWorkflowsPage />)} />
          <Route path="/admin/approvals/:id" element={withSuspense(<ApprovalDetailPage />)} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "ADMIN", "EXAM_CONTROLLER"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/student-enrolments" element={withSuspense(<StudentEnrolmentsPage />)} />
          <Route path="/admin/assessment-schemes" element={withSuspense(<AssessmentSchemesPage />)} />
          <Route path="/admin/enrolments" element={<Navigate to="/admin/student-enrolments" replace />} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/universities" element={withSuspense(<UniversityMasterPage />)} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "ADMIN"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/academic-masters" element={withSuspense(<AcademicMastersPage />)} />
          <Route path="/admin/academic-structure" element={withSuspense(<AcademicStructurePage />)} />
          <Route path="/admin/subjects" element={withSuspense(<SubjectsPage />)} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "ADMIN", "EXAM_CONTROLLER"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/admissions" element={withSuspense(<AdmissionsPage />)} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "ADMIN", "UNIVERSITY_ADMIN", "EXAM_CONTROLLER"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/departments" element={withSuspense(<DepartmentsPage />)} />
          <Route path="/admin/departments/create" element={withSuspense(<DepartmentFormPage />)} />
          <Route path="/admin/departments/:id/edit" element={withSuspense(<DepartmentFormPage />)} />
          <Route path="/admin/users" element={withSuspense(<UserManagementPage />)} />
          <Route path="/admin/users/create" element={withSuspense(<UserCreatePage />)} />
          <Route path="/admin/roles/create" element={withSuspense(<RoleCreatePage />)} />
          <Route path="/admin/rbac" element={withSuspense(<TenantRbacPage />)} />
        </Route>
      </Route>

      <Route path="/forbidden" element={<ForbiddenPage />} />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}