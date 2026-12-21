import { describe, expect, it } from "vitest";

import { installationVersionSchema } from "@/selfhosted/features/installation-version/domain/installation-version";
import {
  BEHIND,
  BEHIND_ANSWER,
  UNREACHABLE_ANSWER,
} from "@/selfhosted/features/installation-version/domain/installation-version.test-helpers";

describe("installationVersionSchema", () => {
  it("parses every state", () => {
    // when
    const actual = [BEHIND_ANSWER, UNREACHABLE_ANSWER].map((answer) =>
      installationVersionSchema.parse(answer),
    );

    // then
    expect(actual[0]).toEqual(BEHIND);
    expect(actual[1]).toEqual({
      running: {
        version: "0.7.0",
        revision: null,
        releasedAt: null,
        startedAt: new Date("2026-12-19T08:14:00Z"),
      },
      update: {
        state: "UNKNOWN",
        reason: "UNREACHABLE",
        latest: null,
        releasesAhead: 0,
        checkedAt: null,
      },
    });
  });

  it("reads a state or a reason a newer server added as unknown", () => {
    // given
    const answer = {
      ...UNREACHABLE_ANSWER,
      update: {
        ...UNREACHABLE_ANSWER.update,
        state: "AHEAD",
        reason: "TIMED_OUT",
      },
    };

    // when
    const actual = installationVersionSchema.parse(answer);

    // then
    expect(actual.update.state).toBe("UNKNOWN");
    expect(actual.update.reason).toBeNull();
  });

  it("rejects an answer with no running version", () => {
    // when
    const actual = installationVersionSchema.safeParse({
      update: BEHIND_ANSWER.update,
    });

    // then
    expect(actual.success).toBe(false);
  });
});
