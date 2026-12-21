import { ExternalLink } from "lucide-react";
import type { ReactNode } from "react";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { buttonClass } from "@/components/ui/Button";
import { CopyButton } from "@/components/ui/CopyButton";
import { Dialog } from "@/components/ui/Dialog";
import { DialogFooter } from "@/components/ui/DialogFooter";
import { Logo } from "@/components/ui/Logo";
import { Skeleton } from "@/components/ui/Skeleton";
import { StatusChip } from "@/components/ui/StatusChip";
import { failedToLoad } from "@/lib/failed-to-load";
import {
  useInstallationVersion,
  useServedBuild,
} from "@/selfhosted/features/installation-version/api/use-installation-version";
import { BROWSER_BUILD } from "@/selfhosted/features/installation-version/domain/browser-build";
import { diagnostics } from "@/selfhosted/features/installation-version/domain/diagnostics";
import type { InstallationVersion } from "@/selfhosted/features/installation-version/domain/installation-version";
import {
  type Mismatch,
  mismatch,
  unconfirmedMismatch,
} from "@/selfhosted/features/installation-version/domain/mismatch";
import { MismatchLine } from "@/selfhosted/features/installation-version/ui/MismatchLine";
import { UpdateBlock } from "@/selfhosted/features/installation-version/ui/UpdateBlock";
import {
  moment,
  releasedOn,
} from "@/selfhosted/features/installation-version/ui/version-dates";

const RELEASES = "https://github.com/axonia-dev/axonia/releases/tag/v";
const SHORT_REVISION = 7;
const COPY_DIAGNOSTICS = "Copy diagnostics";

type Running = InstallationVersion["running"];

function Masthead({
  version,
  releasedAt,
}: Readonly<{ version: string | null; releasedAt: Date | null }>) {
  return (
    <div className="flex items-center gap-4">
      <Logo size={52} />
      <div className="min-w-0">
        <p className="font-display text-foreground text-4xl leading-none font-semibold tracking-tight tabular-nums">
          {version ?? "unreleased"}
        </p>
        <div className="mt-2.5 flex items-center gap-2">
          <StatusChip tone="neutral" label="Self-hosted" />
          {releasedAt !== null && (
            <span className="text-muted-foreground text-xs whitespace-nowrap">
              {releasedOn(releasedAt)}
            </span>
          )}
        </div>
      </div>
    </div>
  );
}

function Fact({
  term,
  children,
}: Readonly<{ term: string; children: ReactNode }>) {
  return (
    <div className="flex items-center justify-between gap-4 py-2">
      <dt className="text-muted-foreground text-sm">{term}</dt>
      <dd className="text-foreground font-mono text-xs">{children}</dd>
    </div>
  );
}

function Facts({ running }: Readonly<{ running: Running }>) {
  return (
    <dl className="divide-border divide-y">
      {running.revision !== null && (
        <Fact term="Commit">
          <span title={running.revision}>
            {running.revision.slice(0, SHORT_REVISION)}
          </span>
        </Fact>
      )}
      <Fact term="Up since">{moment(running.startedAt)}</Fact>
    </dl>
  );
}

function releaseNotes({ running, update }: InstallationVersion): string | null {
  return running.version === null || update.state === "BEHIND"
    ? null
    : `${RELEASES}${running.version}`;
}

function Footer({
  notes,
  copied,
}: Readonly<{ notes: string | null; copied: string }>) {
  return (
    <DialogFooter className="justify-between">
      {notes === null ? (
        <span />
      ) : (
        <a
          href={notes}
          target="_blank"
          rel="noreferrer"
          className={buttonClass("ghost", "sm", "-ml-3")}
        >
          Release notes
          <ExternalLink aria-hidden className="size-3.5" />
        </a>
      )}
      <CopyButton
        value={copied}
        label={COPY_DIAGNOSTICS}
        text={COPY_DIAGNOSTICS}
      />
    </DialogFooter>
  );
}

/** The edge is asked what it serves only when this tab and the server disagree. */
function useMismatch(server: string | null): {
  line: Mismatch;
  served: string | null;
} {
  const browser = BROWSER_BUILD.version;
  const differs = browser !== null && server !== null && browser !== server;
  const servedBuild = useServedBuild(differs);
  const served = servedBuild.data?.version ?? null;
  if (differs && servedBuild.isError) {
    return { line: unconfirmedMismatch(browser, server), served };
  }
  if (differs && servedBuild.isPending) {
    return { line: { kind: "none" }, served };
  }
  return { line: mismatch(browser, server, served), served };
}

function About({ version }: Readonly<{ version: InstallationVersion }>) {
  const { running } = version;
  const { line, served } = useMismatch(running.version);
  return (
    <>
      <Masthead version={running.version} releasedAt={running.releasedAt} />
      <MismatchLine mismatch={line} />
      <UpdateBlock update={version.update} />
      <Facts running={running} />
      <Footer
        notes={releaseNotes(version)}
        copied={diagnostics(version, BROWSER_BUILD.version, served)}
      />
    </>
  );
}

function AboutBody() {
  const query = useInstallationVersion();
  if (failedToLoad(query)) {
    return (
      <LoadFailed inline message="Version could not be read." query={query} />
    );
  }
  if (query.data === undefined) {
    return (
      <>
        <Masthead version={BROWSER_BUILD.version} releasedAt={null} />
        <Skeleton className="h-16" />
      </>
    );
  }
  return <About version={query.data} />;
}

export function AboutDialog({
  isOpen,
  onOpenChange,
}: Readonly<{ isOpen: boolean; onOpenChange: (isOpen: boolean) => void }>) {
  return (
    <Dialog isOpen={isOpen} onOpenChange={onOpenChange} title="About axonia">
      <AboutBody />
    </Dialog>
  );
}
