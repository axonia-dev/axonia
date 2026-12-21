import {
  Ban,
  Check,
  CircleSlash,
  ExternalLink,
  type LucideIcon,
  TriangleAlert,
  WifiOff,
} from "lucide-react";

import { buttonClass } from "@/components/ui/Button";
import { StatusChip } from "@/components/ui/StatusChip";
import { relativeTime } from "@/lib/period";
import { plural } from "@/lib/plural";
import { useNow } from "@/lib/use-wake-at";
import type {
  InstallationVersion,
  UpdateReason,
} from "@/selfhosted/features/installation-version/domain/installation-version";
import { releasedOn } from "@/selfhosted/features/installation-version/ui/version-dates";

type Update = InstallationVersion["update"];
type Release = NonNullable<Update["latest"]>;

type UnknownCopy = Readonly<{
  title: string;
  detail?: string;
  icon: LucideIcon;
}>;

const UNAVAILABLE = "Update check unavailable";

const NO_REASON: UnknownCopy = { title: UNAVAILABLE, icon: TriangleAlert };

function unknownCopyOf(reason: UpdateReason | null): UnknownCopy {
  switch (reason) {
    case "UNREACHABLE":
      return {
        title: UNAVAILABLE,
        detail: "github.com unreachable from the server",
        icon: WifiOff,
      };
    case "REFUSED":
      return {
        title: UNAVAILABLE,
        detail: "github.com refused the request",
        icon: Ban,
      };
    case "OFF":
      return { title: "Update check off", icon: CircleSlash };
    case "UNRELEASED":
      return {
        title: "No update check for an unreleased build",
        icon: CircleSlash,
      };
    default:
      return NO_REASON;
  }
}

const QUIET_BOX = "border-border rounded-md border px-4 py-3";

/** The server's clock may run ahead of this browser's; a check never reads as in the future. */
function notAfter(at: Date, now: Date): Date {
  return at > now ? now : at;
}

function UpToDate({ checkedAt }: Readonly<{ checkedAt: Date | null }>) {
  const now = useNow();
  return (
    <div className={`${QUIET_BOX} flex items-center justify-between gap-3`}>
      <StatusChip
        tone="success"
        label="Up to date"
        icon={<Check aria-hidden className="size-3.5" />}
      />
      {checkedAt !== null && (
        <span className="text-muted-foreground text-xs">
          Checked {relativeTime(notAfter(checkedAt, now).toISOString(), now)}
        </span>
      )}
    </div>
  );
}

function Unknown({ reason }: Readonly<{ reason: UpdateReason | null }>) {
  const { title, detail, icon: Icon } = unknownCopyOf(reason);
  return (
    <div className={`${QUIET_BOX} flex items-center gap-3`}>
      <Icon aria-hidden className="text-muted-foreground size-4 shrink-0" />
      <div className="min-w-0">
        <p className="text-foreground text-sm font-medium">{title}</p>
        {detail !== undefined && (
          <p className="text-muted-foreground text-xs">{detail}</p>
        )}
      </div>
    </div>
  );
}

function Behind({
  latest,
  releasesAhead,
}: Readonly<{ latest: Release; releasesAhead: number }>) {
  return (
    <div className="border-primary/25 rounded-md border bg-[color-mix(in_srgb,var(--primary)_6%,var(--surface))] p-4">
      <div className="flex items-center justify-between gap-3">
        <StatusChip tone="primary" label="Update available" />
        <span className="text-muted-foreground text-xs">
          {plural(releasesAhead, "release")} ahead
        </span>
      </div>
      <div className="mt-3 flex items-end justify-between gap-3">
        <div className="min-w-0">
          <p className="font-display text-foreground text-2xl leading-none font-semibold tabular-nums">
            {latest.version}
          </p>
          <p className="text-muted-foreground mt-1.5 text-xs whitespace-nowrap">
            {releasedOn(latest.publishedAt)}
          </p>
        </div>
        <a
          href={latest.url}
          target="_blank"
          rel="noreferrer"
          className={buttonClass("primary", "sm")}
        >
          What’s new
          <ExternalLink aria-hidden className="size-3.5" />
        </a>
      </div>
    </div>
  );
}

export function UpdateBlock({ update }: Readonly<{ update: Update }>) {
  if (update.state === "BEHIND" && update.latest !== null) {
    return (
      <Behind latest={update.latest} releasesAhead={update.releasesAhead} />
    );
  }
  if (update.state === "CURRENT") {
    return <UpToDate checkedAt={update.checkedAt} />;
  }
  return <Unknown reason={update.reason} />;
}
