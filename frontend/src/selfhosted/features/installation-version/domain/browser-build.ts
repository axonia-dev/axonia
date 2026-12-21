import { blankToNull } from "@/lib/blank-to-null";

/** The release this bundle was built for, baked in by the image build; null for an unreleased build. */
export const BROWSER_BUILD: Readonly<{
  version: string | null;
  revision: string | null;
}> = Object.freeze({
  version: blankToNull(import.meta.env.VITE_AXONIA_VERSION),
  revision: blankToNull(import.meta.env.VITE_AXONIA_REVISION),
});
