export const installationVersionKeys = {
  all: ["installation-version"] as const,
  version: () => [...installationVersionKeys.all, "version"] as const,
  servedBuild: () => [...installationVersionKeys.all, "served-build"] as const,
};
