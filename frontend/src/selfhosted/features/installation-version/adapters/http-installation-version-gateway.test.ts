import { afterEach, describe, expect, it, vi } from "vitest";

import { httpInstallationVersionGateway } from "@/selfhosted/features/installation-version/adapters/http-installation-version-gateway";
import {
  BEHIND,
  BEHIND_ANSWER,
} from "@/selfhosted/features/installation-version/domain/installation-version.test-helpers";
import { stubFetchJson, urlOf } from "@/test/fetch";

const gateway = httpInstallationVersionGateway;

afterEach(() => {
  vi.restoreAllMocks();
});

describe("httpInstallationVersionGateway", () => {
  it("reads the version path", async () => {
    // given
    const fetchSpy = stubFetchJson(BEHIND_ANSWER);

    // when
    const actual = await gateway.read();

    // then
    expect(urlOf(fetchSpy.mock.calls[0]![0])).toMatch(
      /\/axonia\/installation\/version$/,
    );
    expect(actual).toEqual(BEHIND);
  });

  it("reads the served build bypassing the cache", async () => {
    // given
    const fetchSpy = stubFetchJson({ version: "0.9.1", revision: "abc" });

    // when
    const actual = await gateway.servedBuild();

    // then
    const [input, init] = fetchSpy.mock.calls[0]!;
    expect(urlOf(input)).toBe("/version.json");
    expect(init).toEqual({ cache: "no-store" });
    expect(actual).toEqual({ version: "0.9.1" });
  });

  it("reads no served version from a build that carries none", async () => {
    // given
    stubFetchJson({ version: null, revision: null });

    // when
    const actual = await gateway.servedBuild();

    // then
    expect(actual).toEqual({ version: null });
  });

  it("reads no served version when the edge has no version file", async () => {
    // given
    stubFetchJson({}, 404);

    // when
    const actual = await gateway.servedBuild();

    // then
    expect(actual).toEqual({ version: null });
  });
});
