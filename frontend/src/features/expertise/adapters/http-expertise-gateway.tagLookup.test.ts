import { afterEach, describe, expect, it, vi } from "vitest";

import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";
import { stubFetchJson, urlOf } from "@/test/fetch";

afterEach(() => {
  vi.restoreAllMocks();
});

describe("httpExpertiseGateway - tag lookup", () => {
  it("tagLookupHitsTheTagsEndpointAndParses", async () => {
    // given
    const fetchSpy = stubFetchJson({ matches: ["kafka"], exists: false });

    // when
    const actual = await httpExpertiseGateway.tagLookup("eng", "kaf");

    // then
    expect(urlOf(fetchSpy.mock.calls[0]?.[0])).toContain(
      "/axonia/communities/eng/tags?q=kaf",
    );
    expect(actual).toEqual({ matches: ["kafka"], exists: false });
  });
});
