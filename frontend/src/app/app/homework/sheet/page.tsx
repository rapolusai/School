import type { Metadata } from "next";
import { HomeworkSheetView } from "@/components/views/homework/homework-sheet";

export const metadata: Metadata = { title: "Homework sheet" };

type SearchParams = Record<string, string | string[] | undefined>;

const first = (value: string | string[] | undefined) => (Array.isArray(value) ? value[0] : value);

/** A section's homework for a week, to print for the school diary (students without a phone). */
export default async function Page({ searchParams }: { searchParams: Promise<SearchParams> }) {
  const params = await searchParams;
  return <HomeworkSheetView sectionId={first(params.section)} week={first(params.week)} />;
}
