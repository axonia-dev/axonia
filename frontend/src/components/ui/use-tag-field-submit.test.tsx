import { act, renderHook } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { useTagFieldSubmit } from "@/components/ui/use-tag-field-submit";

function renderSubmit(blocked = false) {
  const submit = vi.fn();
  const hook = renderHook(
    (props: { blocked: boolean }) =>
      useTagFieldSubmit({ submit, blocked: props.blocked }),
    { initialProps: { blocked } },
  );
  return { submit, hook };
}

describe("useTagFieldSubmit", () => {
  it("submits at once while the tag field is idle", () => {
    // given
    const { submit, hook } = renderSubmit();

    // when
    act(() => hook.result.current.requestSubmit());

    // then
    expect(submit).toHaveBeenCalledOnce();
    expect(hook.result.current.isWaiting).toBe(false);
  });

  it("waits while the tag field is busy and submits once it settles with every tag in", () => {
    // given
    const { submit, hook } = renderSubmit();
    act(() => hook.result.current.onBusyChange(true, false));

    // when
    act(() => hook.result.current.requestSubmit());

    // then
    expect(submit).not.toHaveBeenCalled();
    expect(hook.result.current.isWaiting).toBe(true);
    act(() => hook.result.current.onBusyChange(false, false));
    expect(submit).toHaveBeenCalledOnce();
    expect(hook.result.current.isWaiting).toBe(false);
  });

  it("drops the request when the settle left a tag out", () => {
    // given
    const { submit, hook } = renderSubmit();
    act(() => hook.result.current.onBusyChange(true, false));
    act(() => hook.result.current.requestSubmit());

    // when
    act(() => hook.result.current.onBusyChange(false, true));

    // then
    expect(submit).not.toHaveBeenCalled();
    expect(hook.result.current.isWaiting).toBe(false);
  });

  it("keeps waiting through a commit queued behind the one that settled", () => {
    // given
    const { submit, hook } = renderSubmit();
    act(() => hook.result.current.onBusyChange(true, false));
    act(() => hook.result.current.requestSubmit());

    // when
    act(() => {
      hook.result.current.onBusyChange(false, false);
      hook.result.current.onBusyChange(true, false);
    });

    // then
    expect(submit).not.toHaveBeenCalled();
    expect(hook.result.current.isWaiting).toBe(true);
    act(() => hook.result.current.onBusyChange(false, false));
    expect(submit).toHaveBeenCalledOnce();
  });

  it("does not submit a waiting request once the form blocks it", () => {
    // given
    const { submit, hook } = renderSubmit();
    act(() => hook.result.current.onBusyChange(true, false));
    act(() => hook.result.current.requestSubmit());
    hook.rerender({ blocked: true });

    // when
    act(() => hook.result.current.onBusyChange(false, false));

    // then
    expect(submit).not.toHaveBeenCalled();
  });

  it("ignores a request the form blocks", () => {
    // given
    const { submit, hook } = renderSubmit(true);

    // when
    act(() => hook.result.current.requestSubmit());

    // then
    expect(submit).not.toHaveBeenCalled();
    expect(hook.result.current.isWaiting).toBe(false);
  });

  it("does not submit when a settle comes with no request waiting", () => {
    // given
    const { submit, hook } = renderSubmit();
    act(() => hook.result.current.onBusyChange(true, false));

    // when
    act(() => hook.result.current.onBusyChange(false, false));

    // then
    expect(submit).not.toHaveBeenCalled();
  });
});
