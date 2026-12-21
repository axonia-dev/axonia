import { ChevronRight } from "lucide-react";

import { cn } from "@/lib/cn";
import { useInstallationVersion } from "@/selfhosted/features/installation-version/api/use-installation-version";
import { BROWSER_BUILD } from "@/selfhosted/features/installation-version/domain/browser-build";
import type { UpdateState } from "@/selfhosted/features/installation-version/domain/installation-version";

function dotOf(state: UpdateState | undefined): string {
  switch (state) {
    case "CURRENT":
      return "bg-success";
    case "BEHIND":
      return "bg-primary";
    default:
      return "bg-muted-foreground/50";
  }
}

/** What the dot says, for a reader who cannot see it; nothing until the server has answered. */
function spokenStateOf(state: UpdateState | undefined): string | null {
  switch (state) {
    case "CURRENT":
      return "Up to date";
    case "BEHIND":
      return "Update available";
    case "UNKNOWN":
      return "Update check unavailable";
    default:
      return null;
  }
}

/** The visible text never changes with the update state: only the dot says whether a newer
 *  release exists, and a screen reader hears it instead. */
export function VersionMenuRow() {
  const { data } = useInstallationVersion();
  const version =
    data === undefined ? BROWSER_BUILD.version : data.running.version;
  const state = data?.update.state;
  const spokenState = spokenStateOf(state);
  return (
    <span className="flex w-full items-center justify-between gap-3">
      <span className="flex items-center gap-2">
        <span
          aria-hidden
          className={cn("size-1.5 shrink-0 rounded-full", dotOf(state))}
        />
        <span className="text-muted-foreground text-xs">Self-hosted</span>
      </span>
      <span className="text-muted-foreground flex items-center gap-1 font-mono text-xs">
        {version === null ? "unreleased" : `v${version}`}
        {spokenState !== null && (
          <span className="sr-only">{`, ${spokenState}`}</span>
        )}
        <ChevronRight aria-hidden className="size-3" />
      </span>
    </span>
  );
}
