import { Suspense, lazy } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import LoginPage from "../modules/auth/LoginPage";
import ProtectedRoute from "./ProtectedRoute";
import RootRedirect from "./RootRedirect";
import ForbiddenPage from "../modules/common/ForbiddenPage";
import NotFoundPage from "../modules/common/NotFoundPage";
import StudentShell from "../modules/student/StudentShell";
import ExamAssignmentDashboard from "../modules/common/ExamAssignmentDashboard";
import ExamManagementDashboard from "../modules/common/ExamManagementDashboard";
import QuestionBankPage from "../modules/common/QuestionBankPage";
import DepartmentsPage from "../modules/common/DepartmentsPage";
import UniversityMasterPage from "../modules/common/UniversityMasterPage";
import AcademicMastersPage from "../modules/common/AcademicMastersPage";
import AcademicStructurePage from "../modules/common/AcademicStructurePage";
import SubjectsPage from "../modules/common/SubjectsPage";
import StudentEnrolmentsPage from "../modules/common/StudentEnrolmentsPage";
import AssessmentSchemesPage from "../modules/common/AssessmentSchemesPage";
import DescriptiveQuestionsPage from "../modules/common/DescriptiveQuestionsPage";
import ApprovalWorkflowsPage from "../modules/common/ApprovalWorkflowsPage";
import ApprovalDetailPage from "../modules/common/ApprovalDetailPage";
import DepartmentFormPage from "../modules/common/DepartmentFormPage";
import UserManagementPage from "../modules/common/UserManagementPage";
import UserCreatePage from "../modules/common/UserCreatePage";
import RoleCreatePage from "../modules/common/RoleCreatePage";
import ProfilePage from "../modules/common/ProfilePage";
import RoleDashboardPage from "../modules/common/RoleDashboardPage";
import PlatformAdminPage from "../modules/common/PlatformAdminPage";
import MultiUniversityAdminPage from "../modules/common/MultiUniversityAdminPage";
import TenantRbacPage from "../modules/common/TenantRbacPage";
import AdmissionsPage from "../modules/common/AdmissionsPage";
import QuestionPaperBlueprintPage from "../modules/common/QuestionPaperBlueprintPage";
import ManagementShell from "../modules/common/ManagementShell";

const ShowcasePage = lazy(() => import("../modules/showcase/ShowcasePage"));

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<RootRedirect />} />
      <Route path="/login" element={<LoginPage />} />
      <Route
        path="/showcase"
        element={(
          <Suspense fallback={null}>
            <ShowcasePage />
          </Suspense>
        )}
      />

  
      <Route element={<ProtectedRoute allow={["STUDENT"]} />}>
        <Route path="/student/*" element={<StudentShell />} />
      </Route>
      <Route element={<ProtectedRoute allow={["DEPARTMENT", "DEPARTMENT_ADMIN", "FACULTY"]} />}>
       <Route element={<ManagementShell />}>
         <Route path="/department/dashboard" element={<RoleDashboardPage />} />
         <Route path="/department/admissions" element={<AdmissionsPage />} />
         <Route path="/department/question-bank" element={<QuestionBankPage />} />
         <Route path="/department/departments" element={<DepartmentsPage />} />
         <Route path="/department/approvals" element={<ApprovalWorkflowsPage />} />
         <Route path="/department/approvals/:id" element={<ApprovalDetailPage />} />
         <Route path="/department/profile" element={<ProfilePage />} />
         <Route path="/department/*" element={<ExamAssignmentDashboard />} />
       </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["CONSULTANT"]} />}>
       <Route element={<ManagementShell />}>
         <Route path="/consultant/admissions" element={<AdmissionsPage />} />
         <Route path="/consultant/profile" element={<ProfilePage />} />
         <Route path="/consultant/*" element={<ExamAssignmentDashboard />} />
       </Route>
      </Route>
       <Route element={<ProtectedRoute allow={["TEAMLEADER"]} />}>
       <Route element={<ManagementShell />}>
         <Route path="/teamleader/admissions" element={<AdmissionsPage />} />
         <Route path="/teamleader/profile" element={<ProfilePage />} />
         <Route path="/teamleader/*" element={<ExamAssignmentDashboard />} />
       </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["VENDOR"]} />}>
       <Route element={<ManagementShell />}>
         <Route path="/vendor/admissions" element={<AdmissionsPage />} />
         <Route path="/vendor/profile" element={<ProfilePage />} />
         <Route path="/vendor/*" element={<Navigate to="/vendor/admissions" replace />} />
       </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/platform/*" element={<PlatformAdminPage />} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/multi-university/*" element={<MultiUniversityAdminPage />} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "ADMIN", "UNIVERSITY_ADMIN", "EXAM_CONTROLLER", "EVALUATOR", "INVIGILATOR", "EXAMINER", "PROCTOR"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/profile" element={<ProfilePage />} />
          <Route path="/admin/dashboard" element={<RoleDashboardPage />} />
          <Route path="/admin/*" element={<ExamManagementDashboard />} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "ADMIN", "UNIVERSITY_ADMIN", "EXAM_CONTROLLER", "EXAMINER", "EVALUATOR"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/question-bank" element={<QuestionBankPage />} />
          <Route path="/admin/blueprints" element={<QuestionPaperBlueprintPage />} />
          <Route path="/admin/descriptive-questions" element={<DescriptiveQuestionsPage />} />
          <Route path="/admin/approvals" element={<ApprovalWorkflowsPage />} />
          <Route path="/admin/approvals/:id" element={<ApprovalDetailPage />} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "ADMIN", "UNIVERSITY_ADMIN", "EXAM_CONTROLLER"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/student-enrolments" element={<StudentEnrolmentsPage />} />
          <Route path="/admin/assessment-schemes" element={<AssessmentSchemesPage />} />
          <Route path="/admin/enrolments" element={<Navigate to="/admin/student-enrolments" replace />} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/universities" element={<UniversityMasterPage />} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "ADMIN", "UNIVERSITY_ADMIN"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/academic-masters" element={<AcademicMastersPage />} />
          <Route path="/admin/academic-structure" element={<AcademicStructurePage />} />
          <Route path="/admin/subjects" element={<SubjectsPage />} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "ADMIN", "UNIVERSITY_ADMIN", "EXAM_CONTROLLER"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/admissions" element={<AdmissionsPage />} />
          <Route path="/admin/departments" element={<DepartmentsPage />} />
          <Route path="/admin/departments/create" element={<DepartmentFormPage />} />
          <Route path="/admin/departments/:id/edit" element={<DepartmentFormPage />} />
          <Route path="/admin/users" element={<UserManagementPage />} />
          <Route path="/admin/users/create" element={<UserCreatePage />} />
          <Route path="/admin/roles/create" element={<RoleCreatePage />} />
          <Route path="/admin/rbac" element={<TenantRbacPage />} />
        </Route>
      </Route>

      <Route path="/forbidden" element={<ForbiddenPage />} />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}