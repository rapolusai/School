import { SchoolMark } from "./school-mark";

/** The Rapolus "R" brand mark (from rapolu.in), recoloured to the app's green and gold. Decorative: the name next to it carries the meaning. */
export function BrandMark({ size = 34 }: { size?: number }) {
  return (
    <span className="brand-mark" aria-hidden="true" style={size === 34 ? undefined : { width: size, height: size }}>
      {/* eslint-disable-next-line @next/next/no-img-element -- tiny static logo, no optimisation needed */}
      <img src="/brand/rapolus-mark.png" alt="" width={size} height={size} />
    </span>
  );
}

/** The mark and a name. Pass the school's logo file to show its logo in place of the Rapolus mark. */
export function Brand({ name, logoFileId, className }: { name: string; logoFileId?: string | null; className?: string }) {
  return (
    <div className={`brand ${className ?? ""}`}>
      {logoFileId ? <SchoolMark logoFileId={logoFileId} /> : <BrandMark />}
      <span className="brand-name">{name}</span>
    </div>
  );
}
