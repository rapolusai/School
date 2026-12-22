/** The Rapolus "R" brand mark (from rapolu.in), recoloured to the app's green and gold. Decorative: the name next to it carries the meaning. */
export function BrandMark({ size = 34, src }: { size?: number; src?: string | null }) {
  return (
    <span className="brand-mark" aria-hidden="true" style={size === 34 ? undefined : { width: size, height: size }}>
      {/* eslint-disable-next-line @next/next/no-img-element -- tiny logo (static, or the school's own from an object URL) */}
      <img src={src ?? "/brand/rapolus-mark.png"} alt="" width={size} height={size} />
    </span>
  );
}

/** The logo and a name: the school's own logo when it has uploaded one (logoSrc), otherwise the Rapolus mark. */
export function Brand({ name, className, logoSrc }: { name: string; className?: string; logoSrc?: string | null }) {
  return (
    <div className={`brand ${className ?? ""}`}>
      <BrandMark src={logoSrc} />
      <span className="brand-name">{name}</span>
    </div>
  );
}
