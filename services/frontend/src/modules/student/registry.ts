import { lazy, type ComponentType, type LazyExoticComponent } from "react";

const HomeTab = lazy(() => import("./features/StudentHomeTab"));
const EnrolmentTab = lazy(() => import("./features/EnrolmentTab"));
const ExaminationManagementTab = lazy(() => import("./features/ExaminationManagementTab"));
const StudentSubjectsTab = lazy(() => import("./features/StudentSubjectsTab"));
const StudentLmsTab = lazy(() => import("../lms/LmsPanelPage"));
const ProfileTab = lazy(() => import("../common/ProfilePage"));

export type StudentTab = {
  id: string;
  label: string;
  path: string;           // appears as /student/<path>
  order: number;
  enabled: boolean;       // quick switch without deleting code
  component: LazyExoticComponent<ComponentType>;
};

export const STUDENT_TABS: StudentTab[] = [
  { id: "home", label: "Home", path: "home", order: 10, enabled: true,
    component: HomeTab },
  { id: "enrolment", label: "Enrolment", path: "enrolment", order: 20, enabled: true,
    component: EnrolmentTab },
  { id: "subjects", label: "My Subjects", path: "subjects", order: 25, enabled: true,
    component: StudentSubjectsTab },
  { id: "lms", label: "LMS Panel", path: "lms", order: 27, enabled: true,
    component: StudentLmsTab },
  { id: "examination-management", label: "Examination management",
    path: "examination-management", order: 30, enabled: true,
    component: ExaminationManagementTab },
  { id: "profile", label: "My Profile", path: "profile", order: 40, enabled: true,
    component: ProfileTab },

  // Future tabs: fees, admit card, results, profile and notifications.
];