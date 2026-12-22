"use client";

import { useEffect, useState } from "react";
import { getAccessToken } from "@/lib/api";

/*
 * A school's logo is a stored file: GET /api/files/{id} needs the bearer token, so the bytes are fetched once per
 * file id and shown through an object URL. The sidebar and the mobile header share the same download.
 */
const logoUrls = new Map<string, Promise<string | null>>();

function loadLogo(fileId: string): Promise<string | null> {
  let url = logoUrls.get(fileId);
  if (!url) {
    const token = getAccessToken();
    url = fetch(`/api/files/${encodeURIComponent(fileId)}`, {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      credentials: "include",
    })
      .then((res) => (res.ok ? res.blob() : null))
      .then((blob) => (blob ? URL.createObjectURL(blob) : null))
      .catch(() => null);
    // A failed download is not kept, so the next screen tries again.
    void url.then((u) => {
      if (!u) logoUrls.delete(fileId);
    });
    logoUrls.set(fileId, url);
  }
  return url;
}

/** The object URL of a school's logo; null while it loads, when there is none, or when it cannot be fetched. */
export function useSchoolLogo(fileId: string | null | undefined): string | null {
  const [loaded, setLoaded] = useState<{ id: string; url: string | null } | null>(null);
  useEffect(() => {
    if (!fileId) return;
    let cancelled = false;
    void loadLogo(fileId).then((url) => {
      if (!cancelled) setLoaded({ id: fileId, url });
    });
    return () => {
      cancelled = true;
    };
  }, [fileId]);
  return fileId && loaded?.id === fileId ? loaded.url : null;
}

/** The school's own logo once it has one and it has loaded; the Rapolus mark otherwise. Decorative, like BrandMark. */
export function SchoolMark({ logoFileId, size = 34 }: { logoFileId?: string | null; size?: number }) {
  const url = useSchoolLogo(logoFileId);
  return (
    <span
      className={url ? "brand-mark brand-mark-school" : "brand-mark"}
      aria-hidden="true"
      data-testid={url ? "school-logo" : undefined}
      style={size === 34 ? undefined : { width: size, height: size }}
    >
      {/* Until the school's logo has loaded (or when it has none) this is the Rapolus mark, as in BrandMark. */}
      {/* eslint-disable-next-line @next/next/no-img-element -- an object URL from the API or the tiny static mark */}
      <img src={url ?? "/brand/rapolus-mark.png"} alt="" width={size} height={size} />
    </span>
  );
}
