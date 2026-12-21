import type { InstallationVersion } from "@/selfhosted/features/installation-version/domain/installation-version";

/** The endpoint's documented answer, verbatim: the seam's one copy. */
export const BEHIND_ANSWER = {
  running: {
    version: "0.7.0",
    revision: "9f2c41a0d3b5e6f7a8b9c0d1e2f3a4b5c6d7e8f9",
    releasedAt: "2026-11-18T10:00:00Z",
    startedAt: "2026-12-19T08:14:00Z",
  },
  update: {
    state: "BEHIND",
    reason: null,
    latest: {
      version: "0.9.1",
      publishedAt: "2026-12-15T09:00:00Z",
      url: "https://github.com/axonia-dev/axonia/releases/tag/v0.9.1",
    },
    releasesAhead: 3,
    checkedAt: "2026-12-21T09:46:00Z",
  },
} as const;

export const UNREACHABLE_ANSWER = {
  running: {
    version: "0.7.0",
    revision: null,
    releasedAt: null,
    startedAt: "2026-12-19T08:14:00Z",
  },
  update: {
    state: "UNKNOWN",
    reason: "UNREACHABLE",
    latest: null,
    releasesAhead: 0,
    checkedAt: null,
  },
} as const;

export const BEHIND: InstallationVersion = {
  running: {
    version: "0.7.0",
    revision: "9f2c41a0d3b5e6f7a8b9c0d1e2f3a4b5c6d7e8f9",
    releasedAt: new Date("2026-11-18T10:00:00Z"),
    startedAt: new Date("2026-12-19T08:14:00Z"),
  },
  update: {
    state: "BEHIND",
    reason: null,
    latest: {
      version: "0.9.1",
      publishedAt: new Date("2026-12-15T09:00:00Z"),
      url: "https://github.com/axonia-dev/axonia/releases/tag/v0.9.1",
    },
    releasesAhead: 3,
    checkedAt: new Date("2026-12-21T09:46:00Z"),
  },
};

/** As the server sends it: `latest` names the newest release in every state, here the running one. */
export const CURRENT: InstallationVersion = {
  ...BEHIND,
  update: {
    state: "CURRENT",
    reason: null,
    latest: {
      version: "0.7.0",
      publishedAt: new Date("2026-11-18T10:00:00Z"),
      url: "https://github.com/axonia-dev/axonia/releases/tag/v0.7.0",
    },
    releasesAhead: 0,
    checkedAt: new Date("2026-12-21T09:46:00Z"),
  },
};

export function unknown(
  reason: NonNullable<InstallationVersion["update"]["reason"]>,
): InstallationVersion {
  return {
    ...BEHIND,
    update: {
      state: "UNKNOWN",
      reason,
      latest: null,
      releasesAhead: 0,
      checkedAt: null,
    },
  };
}

export const UNRELEASED: InstallationVersion = {
  running: {
    version: null,
    revision: "9f2c41a0d3b5e6f7a8b9c0d1e2f3a4b5c6d7e8f9",
    releasedAt: null,
    startedAt: new Date("2026-12-19T08:14:00Z"),
  },
  update: {
    state: "UNKNOWN",
    reason: "UNRELEASED",
    latest: null,
    releasesAhead: 0,
    checkedAt: null,
  },
};
