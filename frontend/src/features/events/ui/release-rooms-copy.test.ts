import { describe, expect, it } from "vitest";

import type { SessionRoom } from "@/features/events/domain/session-room";
import { formatReleaseInstant } from "@/features/events/ui/release-copy";
import { isPostable, roomHint } from "@/features/events/ui/release-rooms-copy";

const SENT_AT = "2026-12-09T14:03:00Z";

function room(
  state: SessionRoom["state"],
  sentAt: string | null = null,
): SessionRoom {
  return { id: 1, name: "Design guild", state, sentAt };
}

describe("roomHint", () => {
  it("states a sent room with the time it went out", () => {
    expect(roomHint(room("SENT", SENT_AT))).toBe(
      `Sent ${formatReleaseInstant(SENT_AT)}`,
    );
  });

  it("states a sent room without a time as plain Sent", () => {
    expect(roomHint(room("SENT"))).toBe("Sent");
  });

  it.each([
    ["SENDING", "Sending"],
    ["SEND_NOW", "Send now"],
    ["SEND_AGAIN", "Failed, send again"],
    ["NOT_SENT", "Not sent"],
  ] as const)("states %s as %s", (state, hint) => {
    expect(roomHint(room(state))).toBe(hint);
  });
});

describe("isPostable", () => {
  it.each([
    ["SEND_NOW", true],
    ["SEND_AGAIN", true],
    ["SENT", false],
    ["SENDING", false],
    ["NOT_SENT", false],
  ] as const)("%s is %s", (state, postable) => {
    expect(isPostable(room(state))).toBe(postable);
  });
});
