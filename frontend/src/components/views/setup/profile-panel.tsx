"use client";

import { useContext, useRef, useState } from "react";
import { ImageUp, Trash2 } from "lucide-react";
import { useSchoolLogo } from "@/components/school-mark";
import { TextAreaField, TextField } from "@/components/ui/field";
import { ErrorState, FormAlert, LoadingRows } from "@/components/ui/states";
import { useToast } from "@/components/ui/toast";
import { api, toApiError } from "@/lib/api";
import { AuthContext } from "@/lib/auth";
import { errorMessage } from "@/lib/error-message";
import { sendForm } from "@/lib/files-api";
import { translateOr, useI18n } from "@/lib/i18n";
import type { SchoolProfile, SchoolProfileRequest } from "@/lib/types";
import { useApiData } from "@/lib/use-api-data";
import { useForm, type Problems } from "@/lib/use-form";
import { isValidEmail, isValidSchoolPhone, UDISE_PATTERN } from "@/lib/validation";

export function validateProfile(values: SchoolProfileRequest): Problems {
  const problems: Problems = {};
  if (values.address.trim().length > 500) problems.address = "validation.tooLong";
  if (values.phone.trim() && !isValidSchoolPhone(values.phone)) problems.phone = "setup.profile.phoneFormat";
  if (values.contactEmail.trim() && !isValidEmail(values.contactEmail)) problems.contactEmail = "validation.email";
  if (values.udiseCode.trim() && !UDISE_PATTERN.test(values.udiseCode.trim())) problems.udiseCode = "setup.profile.udiseFormat";
  return problems;
}

const toValues = (profile: SchoolProfile): SchoolProfileRequest => ({
  address: profile.address ?? "",
  phone: profile.phone ?? "",
  contactEmail: profile.contactEmail ?? "",
  udiseCode: profile.udiseCode ?? "",
});

function ProfileForm({ profile, onSaved }: { profile: SchoolProfile; onSaved: (p: SchoolProfile) => void }) {
  const { t } = useI18n();
  const { toast } = useToast();
  const form = useForm<SchoolProfileRequest>(toValues(profile));

  const onSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!form.check(validateProfile(form.values), t, event.currentTarget)) return;
    let saved: SchoolProfile | undefined;
    const ok = await form.submit(t, async () => {
      saved = await api.updateSchoolProfile({
        address: form.values.address.trim(),
        phone: form.values.phone.trim(),
        contactEmail: form.values.contactEmail.trim(),
        udiseCode: form.values.udiseCode.trim(),
      });
    });
    if (ok && saved) {
      toast(t("setup.profile.saved"));
      onSaved(saved);
    }
  };

  return (
    <form method="post" className="flex max-w-2xl flex-col gap-3.5" onSubmit={onSubmit} noValidate>
      <FormAlert message={form.formError} />
      <TextAreaField
        label={t("setup.profile.address")}
        name="address"
        rows={3}
        maxLength={500}
        value={form.values.address}
        onChange={(e) => form.set("address", e.target.value)}
        error={form.errors.address}
      />
      <div className="grid2">
        <TextField
          label={t("setup.profile.phone")}
          name="phone"
          type="tel"
          inputMode="tel"
          maxLength={20}
          placeholder={t("setup.profile.phone.placeholder")}
          value={form.values.phone}
          onChange={(e) => form.set("phone", e.target.value)}
          error={form.errors.phone}
        />
        <TextField
          label={t("setup.profile.email")}
          name="contactEmail"
          type="email"
          maxLength={254}
          value={form.values.contactEmail}
          onChange={(e) => form.set("contactEmail", e.target.value)}
          error={form.errors.contactEmail}
        />
      </div>
      <TextField
        label={t("setup.profile.udise")}
        name="udiseCode"
        inputMode="numeric"
        maxLength={11}
        className="[&_input]:font-mono sm:max-w-xs"
        hint={t("setup.profile.udise.hint")}
        value={form.values.udiseCode}
        onChange={(e) => form.set("udiseCode", e.target.value)}
        error={form.errors.udiseCode}
      />
      <div className="pt-1">
        <button type="submit" className="btn btn-primary" disabled={form.submitting}>
          {form.submitting ? t("common.saving") : t("setup.profile.save")}
        </button>
      </div>
    </form>
  );
}

/** The largest logo the API accepts, in bytes (1 MB). */
export const MAX_LOGO_BYTES = 1024 * 1024;
const LOGO_TYPES = ["png", "jpg", "jpeg", "webp"];

/** Why the API would refuse this logo, judged from its name and size; null when it looks fine. Pure. */
export function logoProblem(file: { name: string; size: number }): "setup.logo.type" | "setup.logo.size" | null {
  const dot = file.name.lastIndexOf(".");
  const extension = dot >= 0 ? file.name.slice(dot + 1).toLowerCase() : "";
  if (!LOGO_TYPES.includes(extension) || file.size === 0) return "setup.logo.type";
  if (file.size > MAX_LOGO_BYTES) return "setup.logo.size";
  return null;
}

/** The school's logo: shown to everyone; admins upload, change or remove it. The sidebar follows at once. */
function LogoCard({
  profile,
  canManage,
  onSaved,
}: {
  profile: SchoolProfile;
  canManage: boolean;
  onSaved: (p: SchoolProfile) => void;
}) {
  const { t } = useI18n();
  const { toast } = useToast();
  // The signed-in person is reloaded after a change so the sidebar shows the new logo at once.
  const auth = useContext(AuthContext);
  const input = useRef<HTMLInputElement>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const url = useSchoolLogo(profile.logoFileId);
  const hasLogo = Boolean(profile.logoFileId);

  const done = async (saved: SchoolProfile, message: string) => {
    onSaved(saved);
    await auth?.reloadMe();
    toast(message);
  };

  const upload = async (file: File) => {
    const problem = logoProblem(file);
    if (problem) {
      setError(t(problem));
      return;
    }
    setError(null);
    setBusy(true);
    try {
      const form = new FormData();
      form.append("file", file);
      await done(await sendForm<SchoolProfile>("/api/school/profile/logo", form), t("setup.logo.saved"));
    } catch (e) {
      setError(errorMessage(toApiError(e), t));
    } finally {
      setBusy(false);
      if (input.current) input.current.value = "";
    }
  };

  const remove = async () => {
    setError(null);
    setBusy(true);
    try {
      await done(await api.removeSchoolLogo(), t("setup.logo.removed"));
    } catch (e) {
      setError(errorMessage(toApiError(e), t));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="flex flex-col gap-2" data-testid="school-logo-card">
      <h3 className="text-sm font-semibold">{t("setup.logo.title")}</h3>
      <p className="text-sm text-ink-2">{t("setup.logo.sub")}</p>
      <div className="flex flex-wrap items-center gap-4">
        {hasLogo && url ? (
          // eslint-disable-next-line @next/next/no-img-element -- an object URL from the API, not a static asset
          <img
            src={url}
            alt={t("setup.logo.alt", { name: profile.name })}
            width={72}
            height={72}
            className="rounded-xl bg-white object-contain p-1"
            style={{ width: 72, height: 72 }}
          />
        ) : hasLogo ? (
          <span className="skeleton rounded-xl" style={{ width: 72, height: 72 }} aria-hidden="true" />
        ) : (
          <span className="text-sm text-ink-3">{t("setup.logo.none")}</span>
        )}
        {canManage ? (
          <div className="flex flex-wrap gap-2">
            <input
              ref={input}
              type="file"
              accept=".png,.jpg,.jpeg,.webp,image/png,image/jpeg,image/webp"
              className="sr-only"
              id="school-logo-file"
              aria-describedby="school-logo-hint"
              onChange={(e) => {
                const file = e.target.files?.[0];
                if (file) void upload(file);
              }}
              disabled={busy}
            />
            <button type="button" className="btn" onClick={() => input.current?.click()} disabled={busy}>
              <ImageUp size={16} aria-hidden="true" />
              {busy ? t("setup.logo.uploading") : hasLogo ? t("setup.logo.replace") : t("setup.logo.upload")}
            </button>
            {hasLogo ? (
              <button type="button" className="btn btn-ghost" onClick={() => void remove()} disabled={busy}>
                <Trash2 size={16} aria-hidden="true" />
                {t("setup.logo.remove")}
              </button>
            ) : null}
          </div>
        ) : null}
      </div>
      {canManage ? (
        <p id="school-logo-hint" className="text-xs text-ink-3">
          {t("setup.logo.hint")}
        </p>
      ) : null}
      {error ? (
        <p className="field-error" role="alert">
          {error}
        </p>
      ) : null}
    </div>
  );
}

export function ProfilePanel({ canManage }: { canManage: boolean }) {
  const { t } = useI18n();
  const profile = useApiData("school:profile", api.getSchoolProfile);
  // The last saved copy, so the form shows what was saved without waiting for a reload.
  const [saved, setSaved] = useState<{ version: number; profile: SchoolProfile } | null>(null);
  const data = saved?.profile ?? profile.data;

  return (
    <section className="card" aria-labelledby="profile-title">
      <div className="card-head">
        <div>
          <h2 id="profile-title">{t("setup.profile.title")}</h2>
          <p className="mt-1 text-sm text-ink-2">{t("setup.profile.sub")}</p>
        </div>
      </div>
      {profile.error && !data ? (
        <ErrorState error={profile.error} onRetry={profile.reload} />
      ) : !data ? (
        <LoadingRows rows={3} />
      ) : (
        <div className="flex flex-col gap-5">
          <dl className="kv">
            <dt>{t("setup.profile.name")}</dt>
            <dd>{data.name}</dd>
            <dt>{t("dashboard.school.code")}</dt>
            <dd className="mono">{data.code}</dd>
            <dt>{t("dashboard.school.board")}</dt>
            <dd>{translateOr(t, `board.${data.board}`, data.board)}</dd>
            <dt>{t("dashboard.school.city")}</dt>
            <dd>{data.city ?? "—"}</dd>
            {!canManage ? (
              <>
                <dt>{t("setup.profile.address")}</dt>
                <dd className="whitespace-pre-line">{data.address ?? "—"}</dd>
                <dt>{t("setup.profile.phone")}</dt>
                <dd>{data.phone ?? "—"}</dd>
                <dt>{t("setup.profile.email")}</dt>
                <dd>{data.contactEmail ?? "—"}</dd>
                <dt>{t("setup.profile.udise")}</dt>
                <dd className="mono">{data.udiseCode ?? "—"}</dd>
              </>
            ) : null}
          </dl>
          <LogoCard
            profile={data}
            canManage={canManage}
            onSaved={(next) => setSaved((prev) => ({ version: (prev?.version ?? 0) + 1, profile: next }))}
          />
          {canManage ? (
            <ProfileForm
              key={saved?.version ?? 0}
              profile={data}
              onSaved={(next) => setSaved((prev) => ({ version: (prev?.version ?? 0) + 1, profile: next }))}
            />
          ) : null}
        </div>
      )}
    </section>
  );
}
