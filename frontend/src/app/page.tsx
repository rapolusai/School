import type { Metadata } from "next";
import { LandingView } from "@/components/views/landing-view";

export const metadata: Metadata = {
  title: { absolute: "Akshara School Cloud · School management for Indian schools" },
  description:
    "Admissions, attendance, fees, exams, timetable, staff, transport and WhatsApp notices for Indian schools, in English, Hindi and Telugu. 14-day free trial.",
};

/** The public home page. Someone already signed in is sent on to /app by the view. */
export default function Home() {
  return <LandingView />;
}
