import { createElement, lazy, type ComponentType, type LazyExoticComponent } from "react";

const HomeTab = () => createElement("div", null, "Home");
const EnrolmentTab = () => createElement("div", null, "Enrolment");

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
    component: lazy(() => Promise.resolve({ default: HomeTab })) },
  { id: "enrolment", label: "Enrolment", path: "enrolment", order: 20, enabled: true,
    component: lazy(() => Promise.resolve({ default: EnrolmentTab })) },

  // Future tabs: create the folder first, then add its line here. Examples:
  // fees, exams (your Module 2 student screens), admit card, results, profile, notifications
];