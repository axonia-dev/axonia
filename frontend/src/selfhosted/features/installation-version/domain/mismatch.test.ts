import { describe, expect, it } from "vitest";

import {
  mismatch,
  unconfirmedMismatch,
} from "@/selfhosted/features/installation-version/domain/mismatch";

describe("mismatch", () => {
  it.each([
    [null, "0.9.1", "0.9.1"],
    ["0.7.0", null, null],
    [null, null, null],
  ])(
    "draws no mismatch line when a version is missing (browser %s, server %s)",
    (browser, server, served) => {
      // when
      const actual = mismatch(browser, server, served);

      // then
      expect(actual).toEqual({ kind: "none" });
    },
  );

  it("reads equal versions as no mismatch", () => {
    // when
    const actual = mismatch("0.9.1", "0.9.1", null);

    // then
    expect(actual).toEqual({ kind: "none" });
  });

  it("reads an edge serving the server's version as a stale tab", () => {
    // when
    const actual = mismatch("0.7.0", "0.9.1", "0.9.1");

    // then
    expect(actual).toEqual({ kind: "staleTab", tab: "0.7.0" });
  });

  it("names only the tab and the server when the edge could not say", () => {
    // when
    const actual = unconfirmedMismatch("0.7.0", "0.9.1");

    // then
    expect(actual).toEqual({
      kind: "tabAndServer",
      tab: "0.7.0",
      server: "0.9.1",
    });
  });

  it.each([
    [null, "0.9.1"],
    ["0.9.1", "0.9.1"],
  ])(
    "draws nothing unconfirmed when a version is missing or equal (tab %s)",
    (browser, server) => {
      // when
      const actual = unconfirmedMismatch(browser, server);

      // then
      expect(actual).toEqual({ kind: "none" });
    },
  );

  it.each([
    ["0.8.0", "0.8.0"],
    [null, "0.7.0"],
  ])("otherwise names the parts that differ (served %s)", (served, edge) => {
    // when
    const actual = mismatch("0.7.0", "0.9.1", served);

    // then
    expect(actual).toEqual({ kind: "parts", edge, server: "0.9.1" });
  });
});
