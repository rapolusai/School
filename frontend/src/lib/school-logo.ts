"use client";

import { useEffect, useSyncExternalStore } from "react";
import { api, getAccessToken } from "@/lib/api";
import { sendForm } from "@/lib/files-api";

/**
 * The signed-in school's own logo as an object URL, shared by the sidebar, the top bar and the profile page. Loaded
 * once per sign-in; null while loading, when the school has no logo, or for the Super Admin (no school).
 */
type State = { tenantId: string | null; url: string | null };

let state: State = { tenantId: null, url: null };
let loading: string | null = null;
const listeners = new Set<() => void>();

function publish(next: State) {
  if (state.url && state.url !== next.url) URL.revokeObjectURL(state.url);
  state = next;
  listeners.forEach((listener) => listener());
}

async function fetchLogo(tenantId: string) {
  loading = tenantId;
  try {
    const { fileId } = await api.getSchoolLogo();
    if (!fileId) {
      publish({ tenantId, url: null });
      return;
    }
    const token = getAccessToken();
    const res = await fetch(`/api/files/${encodeURIComponent(fileId)}`, {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      credentials: "include",
    });
    publish({ tenantId, url: res.ok ? URL.createObjectURL(await res.blob()) : null });
  } catch {
    publish({ tenantId, url: null });
  } finally {
    loading = null;
  }
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

/** The logo URL for this school, or null (then the Rapolus mark is shown). */
export function useSchoolLogo(tenantId: string | null): string | null {
  const snapshot = useSyncExternalStore(
    subscribe,
    () => state,
    () => state,
  );
  useEffect(() => {
    if (!tenantId) return;
    if (state.tenantId !== tenantId && loading !== tenantId) void fetchLogo(tenantId);
  }, [tenantId]);
  return tenantId && snapshot.tenantId === tenantId ? snapshot.url : null;
}

/** Uploads a new logo (PNG, JPG or WEBP) and shows it everywhere straight away. */
export async function uploadSchoolLogo(tenantId: string, file: File): Promise<void> {
  const form = new FormData();
  form.append("file", file);
  await sendForm<{ fileId: string }>("/api/school/profile/logo", form);
  await fetchLogo(tenantId);
}

export async function removeSchoolLogo(tenantId: string): Promise<void> {
  await api.removeSchoolLogo();
  publish({ tenantId, url: null });
}
