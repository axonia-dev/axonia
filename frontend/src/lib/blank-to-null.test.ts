import { describe, expect, it } from "vitest";

import { blankToNull } from "@/lib/blank-to-null";

describe("blankToNull", () => {
  it.each([
    [undefined, null],
    ["", null],
    ["  ", null],
    [" 0.9.1 ", "0.9.1"],
  ])("reads %o as %o", (value, expected) => {
    // when
    const actual = blankToNull(value);

    // then
    expect(actual).toBe(expected);
  });
});
