import { useEffect, useRef, useState } from "react";

interface TagFieldSubmitOptions {
  submit: () => void;
  /** The form's own reasons not to submit; a request made meanwhile is ignored. */
  blocked: boolean;
}

export interface TagFieldSubmit {
  /** Hand to the tag field's `onBusyChange`. */
  onBusyChange: (busy: boolean, leftOut: boolean) => void;
  /** Submits now, or once the tag field settles with every typed tag in. */
  requestSubmit: () => void;
  /** A request waits for the tag field to settle. */
  isWaiting: boolean;
}

/**
 * Lets a form submit while its tag field is still committing typed text, without losing the click
 * and without sending the tags as they were before the commit: the request waits for the field to
 * settle and runs after the render that holds the new tags. A settle that left a tag out (the
 * member cancelled it) drops the request.
 */
export function useTagFieldSubmit({
  submit,
  blocked,
}: Readonly<TagFieldSubmitOptions>): TagFieldSubmit {
  const [isWaiting, setWaiting] = useState(false);
  const busy = useRef(false);
  const waiting = useRef(false);
  const due = useRef(false);

  useEffect(() => {
    if (!due.current) return;
    due.current = false;
    if (!blocked) submit();
  });

  function wait(next: boolean) {
    waiting.current = next;
    setWaiting(next);
  }

  function onBusyChange(next: boolean, leftOut: boolean) {
    busy.current = next;
    if (next) {
      // A commit queued behind the one that just settled: keep waiting for it too.
      if (due.current) wait(true);
      due.current = false;
      return;
    }
    if (!waiting.current) return;
    wait(false);
    due.current = !leftOut;
  }

  function requestSubmit() {
    if (blocked) return;
    if (busy.current) wait(true);
    else submit();
  }

  return { onBusyChange, requestSubmit, isWaiting };
}
