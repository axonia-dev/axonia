import { useInstallationVersion } from "@/selfhosted/features/installation-version/api/use-installation-version";

/** Renders nothing: it reads the version as soon as the account menu mounts. */
export function VersionPrefetch() {
  useInstallationVersion();
  return null;
}
