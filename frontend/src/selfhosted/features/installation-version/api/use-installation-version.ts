import { useQuery } from "@tanstack/react-query";

import { httpInstallationVersionGateway } from "@/selfhosted/features/installation-version/adapters/http-installation-version-gateway";
import { installationVersionKeys } from "@/selfhosted/features/installation-version/api/query-keys";

const gateway = httpInstallationVersionGateway;

const AN_HOUR_MS = 60 * 60 * 1000;

/** Read once the session exists, so the menu's dot is already coloured when it opens. */
export function useInstallationVersion() {
  return useQuery({
    queryKey: installationVersionKeys.version(),
    queryFn: () => gateway.read(),
    staleTime: AN_HOUR_MS,
  });
}

export function useServedBuild(enabled: boolean) {
  return useQuery({
    queryKey: installationVersionKeys.servedBuild(),
    queryFn: () => gateway.servedBuild(),
    enabled,
    // One look when the dialog opens: a failure is shown as such rather than retried behind it.
    retry: false,
  });
}
