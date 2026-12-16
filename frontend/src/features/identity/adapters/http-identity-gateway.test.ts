import { afterEach, describe, expect, it, vi } from "vitest";

import { httpIdentityGateway } from "@/features/identity/adapters/http-identity-gateway";

const alice = {
  id: "11111111-1111-1111-1111-111111111111",
  displayName: "Alice Anderson",
  email: "alice@example.com",
  memberStatus: "PRESENT",
};

function mockJson(body: unknown) {
  return vi.spyOn(globalThis, "fetch").mockResolvedValue(
    new Response(JSON.stringify(body), {
      status: 200,
      headers: { "content-type": "application/json" },
    }),
  );
}

function idsSent(init: RequestInit | undefined): string[] {
  const body = typeof init?.body === "string" ? init.body : "{}";
  return (JSON.parse(body) as { ids?: string[] }).ids ?? [];
}

afterEach(() => {
  vi.restoreAllMocks();
});

describe("httpIdentityGateway", () => {
  it("me fetches and parses the caller profile", async () => {
    // given
    const spy = mockJson(alice);

    // when
    const actual = await httpIdentityGateway.me();

    // then
    expect(actual).toEqual({
      ...alice,
      avatarIsOwn: false,
      timeZoneIsOwn: false,
    });
    const [requestInfo] = spy.mock.calls[0] ?? [];
    expect(typeof requestInfo === "string" ? requestInfo : "").toContain(
      "/axonia/me",
    );
  });

  it("resolve sends the ids in the body, so a long batch never lengthens the URL", async () => {
    // given
    const spy = mockJson([alice]);

    // when
    const actual = await httpIdentityGateway.resolve([alice.id, "other-sub"]);

    // then
    expect(actual).toEqual([
      { ...alice, avatarIsOwn: false, timeZoneIsOwn: false },
    ]);
    const [requestInfo, init] = spy.mock.calls[0] ?? [];
    expect(typeof requestInfo === "string" ? requestInfo : "").toContain(
      "/axonia/users/resolve",
    );
    expect(init?.method).toBe("POST");
    expect(init?.body).toBe(JSON.stringify({ ids: [alice.id, "other-sub"] }));
  });

  it("resolve splits a long list into batches the server accepts, and joins the answers in order", async () => {
    // given
    const ids = Array.from({ length: 2001 }, (_, index) => `user-${index}`);
    const spy = vi
      .spyOn(globalThis, "fetch")
      .mockImplementation((_input, init) =>
        Promise.resolve(
          new Response(
            JSON.stringify(
              idsSent(init).map((id) => ({
                id,
                displayName: id,
                memberStatus: "PRESENT",
              })),
            ),
            { status: 200, headers: { "content-type": "application/json" } },
          ),
        ),
      );

    // when
    const actual = await httpIdentityGateway.resolve(ids);

    // then
    const sizes = spy.mock.calls.map(([, init]) => idsSent(init).length);
    expect(sizes).toEqual([1000, 1000, 1]);
    expect(actual.map((user) => user.id)).toEqual(ids);
  });

  it("resolve asks nothing for no ids", async () => {
    // given
    const spy = mockJson([]);

    // when
    const actual = await httpIdentityGateway.resolve([]);

    // then
    expect(actual).toEqual([]);
    expect(spy).not.toHaveBeenCalled();
  });

  it("resolve rejects a malformed payload", async () => {
    // given
    mockJson([{ nope: true }]);

    // when / then
    await expect(httpIdentityGateway.resolve(["x"])).rejects.toThrow();
  });
});
