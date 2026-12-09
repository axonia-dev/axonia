import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useEffect } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { useNewTagConfirmation } from "@/features/expertise/api/use-new-tag-confirmation";

vi.mock("@/features/expertise/adapters/http-expertise-gateway", () => ({
  httpExpertiseGateway: { tagLookup: vi.fn() },
}));

import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";

const gateway = vi.mocked(httpExpertiseGateway);

const confirmation: { confirmAdd: (candidate: string) => Promise<boolean> } = {
  confirmAdd: () => Promise.resolve(false),
};

const confirmAdd = (candidate: string) => confirmation.confirmAdd(candidate);

function Harness() {
  const hook = useNewTagConfirmation("eng");
  useEffect(() => {
    confirmation.confirmAdd = hook.confirmAdd;
  }, [hook.confirmAdd]);
  return <>{hook.dialog}</>;
}

function renderHarness(
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } }),
) {
  return render(
    <QueryClientProvider client={client}>
      <Harness />
    </QueryClientProvider>,
  );
}

/** Makes every exit animation run forever, as a real browser fading the panel out would for a moment. */
function fadeOutForever() {
  const running = {
    playState: "running",
    finished: new Promise(() => undefined),
  };
  Object.defineProperty(Element.prototype, "getAnimations", {
    configurable: true,
    value: () => [running],
  });
  return {
    restore: () => {
      Reflect.deleteProperty(Element.prototype, "getAnimations");
    },
  };
}

describe("useNewTagConfirmation", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("confirmAdd resolves true without a dialog when the tag exists", async () => {
    // given
    gateway.tagLookup.mockResolvedValue({ matches: ["kafka"], exists: true });
    renderHarness();

    // when
    const actual = await act(() => confirmAdd("kafka"));

    // then
    expect(actual).toBe(true);
    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
  });

  it("confirmAdd resolves false when Cancel is pressed on the dialog", async () => {
    // given
    gateway.tagLookup.mockResolvedValue({ matches: [], exists: false });
    renderHarness();
    let pending!: Promise<boolean>;
    await act(() => {
      pending = confirmAdd("kafak");
      return Promise.resolve();
    });

    // when
    await userEvent.click(
      await screen.findByRole("button", { name: "Cancel" }),
    );

    // then
    expect(await pending).toBe(false);
    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
  });

  it("confirmAdd resolves true when Add is pressed on the dialog", async () => {
    // given
    gateway.tagLookup.mockResolvedValue({ matches: [], exists: false });
    renderHarness();
    let pending!: Promise<boolean>;
    await act(() => {
      pending = confirmAdd("kafak");
      return Promise.resolve();
    });

    // when
    await userEvent.click(
      await screen.findByRole("button", { name: "Add kafak" }),
    );

    // then
    expect(await pending).toBe(true);
  });

  it("confirmAdd resolves true when the lookup fails", async () => {
    // given
    gateway.tagLookup.mockRejectedValue(new Error("boom"));
    renderHarness();

    // when
    const actual = await act(() => confirmAdd("kafak"));

    // then
    expect(actual).toBe(true);
    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
  });

  it("confirmAdd resolves true when the lookup times out", async () => {
    // given
    vi.useFakeTimers();
    gateway.tagLookup.mockReturnValue(new Promise(() => undefined));
    renderHarness();
    let pending!: Promise<boolean>;
    act(() => {
      pending = confirmAdd("kafak");
    });

    // when
    await act(() => vi.advanceTimersByTimeAsync(3000));

    // then
    expect(await pending).toBe(true);
    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
  });

  it("keeps answering after one confirmation fails", async () => {
    // given
    gateway.tagLookup.mockResolvedValue({ matches: ["kafka"], exists: true });
    const client = new QueryClient();
    vi.spyOn(client, "query").mockImplementationOnce(() => {
      throw new Error("cache gone");
    });
    renderHarness(client);
    const failing = confirmAdd("kafak");

    // when
    const actual = await act(() => confirmAdd("kafka"));

    // then
    await expect(failing).rejects.toThrow("cache gone");
    expect(actual).toBe(true);
  });

  it("keeps the candidate on the panel while it fades out", async () => {
    // given
    gateway.tagLookup.mockResolvedValue({ matches: [], exists: false });
    renderHarness();
    let pending!: Promise<boolean>;
    await act(() => {
      pending = confirmAdd("kafak");
      return Promise.resolve();
    });
    const cancel = await screen.findByRole("button", { name: "Cancel" });
    const fading = fadeOutForever();

    try {
      // when
      await userEvent.click(cancel);

      // then
      expect(await pending).toBe(false);
      expect(
        screen.getByText("“kafak” is not a tag in this community yet."),
      ).toBeInTheDocument();
      expect(screen.getByText("Add kafak")).toBeInTheDocument();
    } finally {
      fading.restore();
    }
  });

  it("asks about overlapping calls one after the other, and answers both", async () => {
    // given
    gateway.tagLookup.mockResolvedValue({ matches: [], exists: false });
    renderHarness();
    let first!: Promise<boolean>;
    let second!: Promise<boolean>;
    await act(() => {
      first = confirmAdd("kafak");
      second = confirmAdd("rsut");
      return Promise.resolve();
    });

    // when
    await userEvent.click(
      await screen.findByRole("button", { name: "Add kafak" }),
    );
    await userEvent.click(
      await screen.findByRole("button", { name: "Cancel" }),
    );

    // then
    expect(await first).toBe(true);
    expect(await second).toBe(false);
  });

  it("answers a pending call with false when its owner unmounts", async () => {
    // given
    gateway.tagLookup.mockResolvedValue({ matches: [], exists: false });
    const { unmount } = renderHarness();
    let pending!: Promise<boolean>;
    await act(() => {
      pending = confirmAdd("kafak");
      return Promise.resolve();
    });
    await screen.findByRole("alertdialog");

    // when
    unmount();

    // then
    expect(await pending).toBe(false);
  });

  it("does not retry a failed lookup before adding the tag", async () => {
    // given
    gateway.tagLookup.mockRejectedValue(new Error("boom"));
    renderHarness(
      new QueryClient({ defaultOptions: { queries: { retry: 1 } } }),
    );

    // when
    const actual = await act(() => confirmAdd("kafak"));

    // then
    expect(actual).toBe(true);
    expect(gateway.tagLookup).toHaveBeenCalledTimes(1);
  });
});
