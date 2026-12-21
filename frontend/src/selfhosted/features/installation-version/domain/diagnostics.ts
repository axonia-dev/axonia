import { plural } from "@/lib/plural";
import type { InstallationVersion } from "@/selfhosted/features/installation-version/domain/installation-version";

const UNRELEASED = "unreleased";

function updateLine({ update }: InstallationVersion): string {
  const facts: string[] = [update.state.toLowerCase()];
  if (update.latest !== null) {
    facts.push(`latest ${update.latest.version}`);
  }
  if (update.releasesAhead > 0) {
    facts.push(`${plural(update.releasesAhead, "release")} ahead`);
  }
  if (update.reason !== null) {
    facts.push(update.reason.toLowerCase());
  }
  if (update.checkedAt !== null) {
    facts.push(`checked ${update.checkedAt.toISOString()}`);
  }
  return `update ${facts.join(", ")}`;
}

/** Plain text for a bug report: every version this tab can see, the commit and the update state. */
export function diagnostics(
  version: InstallationVersion,
  browser: string | null,
  served: string | null = null,
): string {
  const { running } = version;
  return [
    "axonia Self-hosted",
    `server ${running.version ?? UNRELEASED}`,
    `edge ${served ?? browser ?? UNRELEASED}`,
    `browser ${browser ?? UNRELEASED}`,
    `commit ${running.revision ?? "unknown"}`,
    `up since ${running.startedAt.toISOString()}`,
    updateLine(version),
  ].join("\n");
}
