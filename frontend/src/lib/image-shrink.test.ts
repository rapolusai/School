import { describe, expect, it } from "vitest";
import { jpegName, shrinkImage, shrinkSize, worthShrinking } from "./image-shrink";

describe("shrinking notebook photos", () => {
  it("scales the long side down to 1600 px and never up", () => {
    expect(shrinkSize(4000, 3000)).toEqual({ width: 1600, height: 1200 });
    expect(shrinkSize(3000, 4000)).toEqual({ width: 1200, height: 1600 });
    expect(shrinkSize(800, 600)).toEqual({ width: 800, height: 600 });
  });

  it("shrinks only big pictures", () => {
    expect(worthShrinking({ type: "image/jpeg", size: 4_000_000 })).toBe(true);
    expect(worthShrinking({ type: "image/png", size: 100_000 })).toBe(false);
    expect(worthShrinking({ type: "application/pdf", size: 4_000_000 })).toBe(false);
  });

  it("names the result .jpg", () => {
    expect(jpegName("IMG_2041.PNG")).toBe("IMG_2041.jpg");
    expect(jpegName("page")).toBe("page.jpg");
  });

  it("leaves a file alone when the browser cannot shrink it", async () => {
    const pdf = new File([new Uint8Array(700_000)], "notes.pdf", { type: "application/pdf" });
    expect(await shrinkImage(pdf)).toBe(pdf);
  });
});
