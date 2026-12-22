"use client";

import { Eye, EyeOff } from "lucide-react";
import { useId, useState } from "react";

import { useI18n } from "@/lib/i18n";

type BaseProps = {
  label: string;
  hint?: string;
  error?: string;
  className?: string;
};

function describedBy(hintId: string, errorId: string, hint?: string, error?: string) {
  return [hint ? hintId : null, error ? errorId : null].filter(Boolean).join(" ") || undefined;
}

type TextFieldProps = BaseProps &
  Omit<React.InputHTMLAttributes<HTMLInputElement>, "className" | "id"> & {
    /** Element rendered at the end of the label row (e.g. a "Generate" button). */
    labelAction?: React.ReactNode;
    /** Decorative icon shown inside the box, at the start. */
    icon?: React.ReactNode;
  };

/** Labelled text input with optional hint and inline error, wired up with aria attributes. */
export function TextField({ label, hint, error, className, labelAction, icon, ...input }: TextFieldProps) {
  const id = useId();
  const hintId = `${id}-hint`;
  const errorId = `${id}-error`;
  const { t } = useI18n();
  const [shown, setShown] = useState(false);
  const isPassword = input.type === "password";
  const toggleLabel = shown ? t("field.hidePassword") : t("field.showPassword");
  const field = (
    <input
      id={id}
      className="input"
      aria-invalid={error ? true : undefined}
      aria-describedby={describedBy(hintId, errorId, hint, error)}
      {...input}
      type={isPassword && shown ? "text" : input.type}
    />
  );
  return (
    <div className={`field ${className ?? ""}`}>
      <div className="flex items-center justify-between gap-2">
        <label htmlFor={id} className="field-label">
          {label}
        </label>
        {labelAction}
      </div>
      {isPassword || icon ? (
        <div className={`${isPassword ? "password-wrap" : ""} ${icon ? "input-icon-wrap" : ""}`}>
          {icon ? (
            <span className="input-icon" aria-hidden="true">
              {icon}
            </span>
          ) : null}
          {field}
          {isPassword ? (
            /* Lets people check what they typed, e.g. a shared demo password. */
            <button
              type="button"
              className="password-toggle"
              aria-label={toggleLabel}
              aria-pressed={shown}
              title={toggleLabel}
              onClick={() => setShown((value) => !value)}
            >
              {shown ? <EyeOff size={18} aria-hidden /> : <Eye size={18} aria-hidden />}
            </button>
          ) : null}
        </div>
      ) : (
        field
      )}
      {hint ? (
        <p id={hintId} className="field-hint">
          {hint}
        </p>
      ) : null}
      {error ? (
        <p id={errorId} className="field-error">
          {error}
        </p>
      ) : null}
    </div>
  );
}

type SelectFieldProps = BaseProps &
  Omit<React.SelectHTMLAttributes<HTMLSelectElement>, "className" | "id"> & {
    options: { value: string; label: string }[];
  };

export function SelectField({ label, hint, error, className, options, ...select }: SelectFieldProps) {
  const id = useId();
  const hintId = `${id}-hint`;
  const errorId = `${id}-error`;
  return (
    <div className={`field ${className ?? ""}`}>
      <label htmlFor={id}>{label}</label>
      <select
        id={id}
        className="input"
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy(hintId, errorId, hint, error)}
        {...select}
      >
        {options.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </select>
      {hint ? (
        <p id={hintId} className="field-hint">
          {hint}
        </p>
      ) : null}
      {error ? (
        <p id={errorId} className="field-error">
          {error}
        </p>
      ) : null}
    </div>
  );
}

type TextAreaFieldProps = BaseProps &
  Omit<React.TextareaHTMLAttributes<HTMLTextAreaElement>, "className" | "id">;

/** Labelled multi-line input, wired up like TextField. */
export function TextAreaField({ label, hint, error, className, ...textarea }: TextAreaFieldProps) {
  const id = useId();
  const hintId = `${id}-hint`;
  const errorId = `${id}-error`;
  return (
    <div className={`field ${className ?? ""}`}>
      <label htmlFor={id} className="field-label">
        {label}
      </label>
      <textarea
        id={id}
        className="input"
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy(hintId, errorId, hint, error)}
        {...textarea}
      />
      {hint ? (
        <p id={hintId} className="field-hint">
          {hint}
        </p>
      ) : null}
      {error ? (
        <p id={errorId} className="field-error">
          {error}
        </p>
      ) : null}
    </div>
  );
}
