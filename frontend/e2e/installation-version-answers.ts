/** What a Self-hosted server answers for its version, in each state the account menu shows. */
export const RUNNING = {
  version: "0.7.0",
  revision: "9f2c41a0d3b5e6f7a8b9c0d1e2f3a4b5c6d7e8f9",
  releasedAt: "2026-11-18T10:00:00Z",
  startedAt: "2026-12-19T08:14:00Z",
};

export const RELEASE_URL =
  "https://github.com/axonia-dev/axonia/releases/tag/v0.9.1";

/** As the server sends it: `latest` names the newest release in every state, here the running one. */
export const CURRENT = {
  running: RUNNING,
  update: {
    state: "CURRENT",
    reason: null,
    latest: {
      version: "0.7.0",
      publishedAt: "2026-11-18T10:00:00Z",
      url: "https://github.com/axonia-dev/axonia/releases/tag/v0.7.0",
    },
    releasesAhead: 0,
    checkedAt: "2026-12-21T09:46:00Z",
  },
};

export const BEHIND = {
  running: RUNNING,
  update: {
    state: "BEHIND",
    reason: null,
    latest: {
      version: "0.9.1",
      publishedAt: "2026-12-15T09:00:00Z",
      url: RELEASE_URL,
    },
    releasesAhead: 3,
    checkedAt: "2026-12-21T09:46:00Z",
  },
};

export const UNREACHABLE = {
  running: RUNNING,
  update: {
    state: "UNKNOWN",
    reason: "UNREACHABLE",
    latest: null,
    releasesAhead: 0,
    checkedAt: null,
  },
};
