import { vi } from "vitest";

/** The expertise gateway for a form test: every tag is already known, so no new-tag dialog interrupts it. */
export const httpExpertiseGateway = {
  tagLookup: vi.fn(() => Promise.resolve({ matches: [], exists: true })),
};
