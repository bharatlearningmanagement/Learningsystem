import { Route, Routes } from "react-router-dom";
import LoginPage from "../modules/auth/LoginPage";
import ProtectedRoute from "./ProtectedRoute";
import RootRedirect from "./RootRedirect";
import DashboardPlaceholder from "../modules/common/DashboardPlaceholder";
import ForbiddenPage from "../modules/common/ForbiddenPage";
import NotFoundPage from "../modules/common/NotFoundPage";
import StudentShell from "../modules/student/StudentShell";

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<RootRedirect />} />
      <Route path="/login" element={<LoginPage />} />

      <Route element={<ProtectedRoute allow={<StudentShell />} />}>
        <Route path="/student/*" element={<DashboardPlaceholder title="Student Dashboard" />} />
      </Route>
      <Route element={<ProtectedRoute allow={["DEPARTMENT"]} />}>
        <Route path="/department/*" element={<DashboardPlaceholder title="Exam Department Dashboard" />} />
      </Route>
      <Route element={<ProtectedRoute allow={["CONSULTANT"]} />}>
        <Route path="/consultant/*" element={<DashboardPlaceholder title="Consultant Dashboard" />} />
      </Route>
       <Route element={<ProtectedRoute allow={["TEAMLEADER"]} />}>
        <Route path="/teamleader/*" element={<DashboardPlaceholder title="Team Leader Dashboard" />} />
      </Route>
      <Route element={<ProtectedRoute allow={["VENDOR"]} />}>
        <Route path="/vendor/*" element={<DashboardPlaceholder title="Vendor Dashboard" />} />
      </Route>
      <Route element={<ProtectedRoute allow={["ADMIN"]} />}>
        <Route path="/admin/*" element={<DashboardPlaceholder title="Admin Dashboard" />} />
      </Route>

      <Route path="/forbidden" element={<ForbiddenPage />} />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}