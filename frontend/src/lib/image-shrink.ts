/*
 * Phone photos of a notebook are often 3–10 MB: too slow on a weak connection and over the 5 MB limit. Before upload,
 * pictures are scaled down to at most 1600 px on the long side and saved as JPEG, which keeps handwriting readable
 * at a few hundred KB. Anything that cannot be shrunk (other file types, old browsers) is sent as it is.
 */

/** Pictures larger than this are shrunk. */
export const SHRINK_OVER_BYTES = 600 * 1024;
export const MAX_SIDE = 1600;

/** The size to draw a picture at so its long side is at most `max`. Pure. */
export function shrinkSize(width: number, height: number, max = MAX_SIDE): { width: number; height: number } {
  const scale = Math.min(1, max / Math.max(width, height, 1));
  return { width: Math.max(1, Math.round(width * scale)), height: Math.max(1, Math.round(height * scale)) };
}

/** True for a JPEG, PNG or WebP picture big enough to be worth shrinking. Pure. */
export function worthShrinking(file: { type: string; size: number }): boolean {
  return /^image\/(jpeg|png|webp)$/i.test(file.type) && file.size > SHRINK_OVER_BYTES;
}

/** "notebook.png" → "notebook.jpg". Pure. */
export function jpegName(name: string): string {
  const base = name.replace(/\.[^./\\]+$/, "");
  return `${base || "photo"}.jpg`;
}

export async function shrinkImage(file: File): Promise<File> {
  if (!worthShrinking(file) || typeof createImageBitmap !== "function" || typeof document === "undefined") {
    return file;
  }
  try {
    const bitmap = await createImageBitmap(file);
    const size = shrinkSize(bitmap.width, bitmap.height);
    const canvas = document.createElement("canvas");
    canvas.width = size.width;
    canvas.height = size.height;
    const context = canvas.getContext("2d");
    if (!context) return file;
    context.drawImage(bitmap, 0, 0, size.width, size.height);
    bitmap.close?.();
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, "image/jpeg", 0.8));
    if (!blob || blob.size >= file.size) return file;
    return new File([blob], jpegName(file.name), { type: "image/jpeg", lastModified: Date.now() });
  } catch {
    return file;
  }
}

/** Shrinks every picture in the list, leaving other files alone. */
export function shrinkImages(files: File[]): Promise<File[]> {
  return Promise.all(files.map(shrinkImage));
}
