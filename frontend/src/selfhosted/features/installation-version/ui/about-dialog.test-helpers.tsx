import { render } from "@testing-library/react";
import { vi } from "vitest";

import {
  useInstallationVersion,
  useServedBuild,
} from "@/selfhosted/features/installation-version/api/use-installation-version";
import type { InstallationVersion } from "@/selfhosted/features/installation-version/domain/installation-version";
import { AboutDialog } from "@/selfhosted/features/installation-version/ui/AboutDialog";

type Answers = Readonly<{
  version?: InstallationVersion | undefined;
  failed?: boolean;
  /** What the edge serves; undefined while unasked or unanswered, FAILED when the read failed. */
  served?: string | null | typeof FAILED | undefined;
}>;

export const FAILED = Symbol("failed");

/** Each file mocks the two hook modules itself; this only says what they answer. */
export function renderAbout({ version, failed = false, served }: Answers) {
  vi.mocked(useInstallationVersion).mockReturnValue({
    data: version,
    errorUpdateCount: failed ? 1 : 0,
    isFetching: false,
    refetch: vi.fn(),
  } as never);
  const answered = served !== undefined && served !== FAILED;
  vi.mocked(useServedBuild).mockReturnValue({
    data: answered ? { version: served } : undefined,
    isPending: served === undefined,
    isError: served === FAILED,
  } as never);
  return render(<AboutDialog isOpen onOpenChange={() => undefined} />);
}
