import { describe, expect, it } from "vitest";

import {
  sessionAudienceSchema,
  suggestedAudience,
} from "@/features/events/domain/audience";

describe("sessionAudienceSchema", () => {
  it("parses a named audience", () => {
    // given
    const raw = {
      recorded: true,
      attendedCount: 3,
      selfAttended: true,
      people: [{ userId: "ada", name: "Ada" }],
      guests: 2,
    };

    // when
    const actual = sessionAudienceSchema.parse(raw);

    // then
    expect(actual).toEqual(raw);
  });

  it("parses the count alone for a reader who may not see names", () => {
    // given
    const raw = {
      recorded: true,
      attendedCount: 14,
      selfAttended: false,
      people: null,
      guests: null,
    };

    // when
    const actual = sessionAudienceSchema.parse(raw);

    // then
    expect(actual.people).toBeNull();
  });

  it("rejects an audience without its recorded flag", () => {
    // given
    const raw = { attendedCount: null, selfAttended: false };

    // when
    const actual = sessionAudienceSchema.safeParse(raw);

    // then
    expect(actual.success).toBe(false);
  });
});

describe("suggestedAudience", () => {
  it("lists the presenters first, then whoever said they would go, each once", () => {
    // when
    const actual = suggestedAudience(["bob", "ada"], ["ada", "cy"]);

    // then
    expect(actual).toEqual(["bob", "ada", "cy"]);
  });
});
