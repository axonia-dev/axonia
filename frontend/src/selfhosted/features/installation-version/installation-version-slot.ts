import type { InstallationVersionSlot } from "@/edition";
import { AboutDialog } from "@/selfhosted/features/installation-version/ui/AboutDialog";
import { VersionMenuRow } from "@/selfhosted/features/installation-version/ui/VersionMenuRow";
import { VersionPrefetch } from "@/selfhosted/features/installation-version/ui/VersionPrefetch";

export const installationVersionSlot: InstallationVersionSlot = {
  Prefetch: VersionPrefetch,
  MenuRow: VersionMenuRow,
  AboutDialog,
};
