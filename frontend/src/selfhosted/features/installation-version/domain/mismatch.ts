export type Mismatch =
  | { kind: "none" }
  | { kind: "staleTab"; tab: string }
  | { kind: "parts"; edge: string; server: string }
  | { kind: "tabAndServer"; tab: string; server: string };

const NONE: Mismatch = { kind: "none" };

/** Said only when the parts differ: a tab opened before an upgrade, or an edge and a server from
 *  two releases. `served` is what the edge serves now, when it has been asked. */
export function mismatch(
  browser: string | null,
  server: string | null,
  served: string | null,
): Mismatch {
  if (browser === null || server === null || browser === server) {
    return NONE;
  }
  if (served === server) {
    return { kind: "staleTab", tab: browser };
  }
  return { kind: "parts", edge: served ?? browser, server };
}

/** Only what this tab knows when the edge could not say what it serves. */
export function unconfirmedMismatch(
  browser: string | null,
  server: string | null,
): Mismatch {
  if (browser === null || server === null || browser === server) {
    return NONE;
  }
  return { kind: "tabAndServer", tab: browser, server };
}
