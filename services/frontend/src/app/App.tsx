import { Route, Routes } from "react-router-dom";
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
import EnrolmentManagementPage from "../modules/common/EnrolmentManagementPage";
import ManagementShell from "../modules/common/ManagementShell";

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<RootRedirect />} />
      <Route path="/login" element={<LoginPage />} />

  
      <Route element={<ProtectedRoute allow={["STUDENT"]} />}>
        <Route path="/student/*" element={<StudentShell />} />
      </Route>
      <Route element={<ProtectedRoute allow={["DEPARTMENT"]} />}>
       <Route element={<ManagementShell />}>
         <Route path="/department/question-bank" element={<QuestionBankPage />} />
         <Route path="/department/departments" element={<DepartmentsPage />} />
         <Route path="/department/*" element={<ExamAssignmentDashboard />} />
       </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["CONSULTANT"]} />}>
       <Route element={<ManagementShell />}>
         <Route path="/consultant/*" element={<ExamAssignmentDashboard />} />
       </Route>
      </Route>
       <Route element={<ProtectedRoute allow={["TEAMLEADER"]} />}>
       <Route element={<ManagementShell />}>
         <Route path="/teamleader/*" element={<ExamAssignmentDashboard />} />
       </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["SUPER_ADMIN", "ADMIN", "EXAMINER", "PROCTOR"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/*" element={<ExamManagementDashboard />} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute allow={["SUPER_ADMIN", "ADMIN"]} />}>
        <Route element={<ManagementShell />}>
          <Route path="/admin/question-bank" element={<QuestionBankPage />} />
          <Route path="/admin/departments" element={<DepartmentsPage />} />
          <Route path="/admin/enrolments" element={<EnrolmentManagementPage />} />
        </Route>
      </Route>

      <Route path="/forbidden" element={<ForbiddenPage />} />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}