import { describe, expect, it } from "vitest";

import { diagnostics } from "@/selfhosted/features/installation-version/domain/diagnostics";
import {
  BEHIND,
  CURRENT,
  unknown,
  UNRELEASED,
} from "@/selfhosted/features/installation-version/domain/installation-version.test-helpers";

describe("diagnostics", () => {
  it("lists the versions, the commit and the update state", () => {
    // when
    const actual = diagnostics(BEHIND, "0.7.0");

    // then
    expect(actual).toBe(
      [
        "axonia Self-hosted",
        "server 0.7.0",
        "edge 0.7.0",
        "browser 0.7.0",
        "commit 9f2c41a0d3b5e6f7a8b9c0d1e2f3a4b5c6d7e8f9",
        "up since 2026-12-19T08:14:00.000Z",
        "update behind, latest 0.9.1, 3 releases ahead, checked 2026-12-21T09:46:00.000Z",
      ].join("\n"),
    );
  });

  it("names the edge by what it serves when that is known", () => {
    // when
    const actual = diagnostics(CURRENT, "0.7.0", "0.9.1");

    // then
    expect(actual).toContain("\nedge 0.9.1\nbrowser 0.7.0\n");
  });

  it("reads an up to date server without counting releases ahead", () => {
    // when
    const actual = diagnostics(CURRENT, "0.7.0");

    // then
    expect(actual).toMatch(
      /\nupdate current, latest 0\.7\.0, checked 2026-12-21T09:46:00\.000Z$/,
    );
    expect(actual).not.toContain("releases ahead");
  });

  it("says why the update state is unknown", () => {
    // when
    const actual = diagnostics(unknown("UNREACHABLE"), "0.7.0");

    // then
    expect(actual).toMatch(/\nupdate unknown, unreachable$/);
  });

  it("reads an unreleased build", () => {
    // when
    const actual = diagnostics(
      { ...UNRELEASED, running: { ...UNRELEASED.running, revision: null } },
      null,
    );

    // then
    expect(actual).toBe(
      [
        "axonia Self-hosted",
        "server unreleased",
        "edge unreleased",
        "browser unreleased",
        "commit unknown",
        "up since 2026-12-19T08:14:00.000Z",
        "update unknown, unreleased",
      ].join("\n"),
    );
  });
});
