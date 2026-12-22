import type { Metadata } from "next";
import { HomeView } from "@/components/views/home-view";

export const metadata: Metadata = {
  title: "Rapolus School Cloud: school management for Indian schools",
  description:
    "Admissions, attendance, fees, exams and messages to parents in one simple app. English, Hindi and Telugu. 14-day free trial.",
};

/** The public home page. Signed-in people use "Sign in", which takes them straight to their dashboard. */
export default function Home() {
  return <HomeView />;
}
