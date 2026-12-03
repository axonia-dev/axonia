import { afterEach, describe, expect, it, vi } from "vitest";

import { httpEventsGateway } from "@/features/events/adapters/http-events-gateway";
import { bodyOf, stubFetchJson, urlOf } from "@/test/fetch";
import { aScheduledSession } from "@/test/session-fixture";

const recorded = aScheduledSession({
  status: "HELD",
  audience: {
    recorded: true,
    attendedCount: 3,
    selfAttended: true,
    people: [{ userId: "ada", name: "Ada" }],
    guests: 2,
  },
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe("httpEventsGateway audience", () => {
  it("recordFollowUp POSTs the audience beside the note and parses the one stored", async () => {
    // given
    const fetchSpy = stubFetchJson(recorded);
    const input = {
      notes: "",
      recordingUrl: "",
      audience: { people: ["ada"], guests: 2 },
    };

    // when
    const actual = await httpEventsGateway.recordFollowUp(10, input);

    // then
    expect(actual.audience).toEqual(recorded.audience);
    expect(urlOf(fetchSpy.mock.calls[0]?.[0])).toContain(
      "/axonia/sessions/10/follow-up",
    );
    expect(bodyOf(fetchSpy)).toEqual(input);
  });

  it("recordFollowUp sends no audience key when none was given", async () => {
    // given
    const fetchSpy = stubFetchJson(recorded);

    // when
    await httpEventsGateway.recordFollowUp(10, { notes: "", recordingUrl: "" });

    // then
    expect(bodyOf(fetchSpy)).not.toHaveProperty("audience");
  });

  it("listAttendance parses a held session's page restricted to the reader's own row", async () => {
    // given
    stubFetchJson({
      content: [
        {
          id: 1,
          sessionId: 10,
          userId: "me",
          createdAt: "2026-09-01T10:00:00Z",
        },
      ],
      page: { totalElements: 1, totalPages: 1, number: 0, size: 100 },
    });

    // when
    const actual = await httpEventsGateway.listAttendance(10, {
      page: 0,
      size: 100,
    });

    // then
    expect(actual.content.map((row) => row.userId)).toEqual(["me"]);
  });

  it("listAttendedSessions GETs the reader's attended sessions in one community", async () => {
    // given
    const row = {
      sessionId: 41,
      communitySlug: "rust-guild",
      communityName: "Rust Guild",
      title: "Ownership in practice",
      scheduledAt: "2026-09-15T12:00:00Z",
    };
    const fetchSpy = stubFetchJson({
      content: [row],
      page: { totalElements: 1, totalPages: 1, number: 0, size: 20 },
    });

    // when
    const actual = await httpEventsGateway.listAttendedSessions({
      community: "rust-guild",
      page: 0,
      size: 20,
    });

    // then
    expect(actual.content).toEqual([row]);
    expect(urlOf(fetchSpy.mock.calls[0]?.[0])).toContain(
      "/axonia/sessions/attended/me?community=rust-guild&page=0&size=20",
    );
  });
});
