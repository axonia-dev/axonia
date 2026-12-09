import { type RefObject, useEffect, useRef } from "react";

export function sameTag(a: string, b: string): boolean {
  return a.toLowerCase() === b.toLowerCase();
}

export function addTag(tags: string[], tag: string): string[] {
  if (tags.some((t) => sameTag(t, tag))) return tags;
  return [...tags, tag];
}

export function splitCandidates(
  raw: string,
  separators: readonly string[],
): string[] {
  return separators
    .reduce<string[]>(
      (parts, separator) => parts.flatMap((part) => part.split(separator)),
      [raw],
    )
    .map((candidate) => candidate.trim())
    .filter(Boolean);
}

/** Writes candidates back as one text the field splits again into the same candidates. */
export function joinCandidates(
  parts: readonly string[],
  separators: readonly string[],
): string {
  const separator = separators[0] ?? ",";
  const glue = separator.trim() === "" ? separator : `${separator} `;
  return parts.filter((part) => part.trim() !== "").join(glue);
}

interface ConfirmInOrder {
  candidates: readonly string[];
  isKnown: (candidate: string) => boolean;
  confirmAdd: (candidate: string) => Promise<boolean>;
  onAsk: () => void;
  onAccept: (candidate: string) => void;
}

/** Resolves with the refused candidate and every one after it, or nothing once all are in. */
async function confirmInOrder({
  candidates,
  isKnown,
  confirmAdd,
  onAsk,
  onAccept,
}: Readonly<ConfirmInOrder>): Promise<readonly string[]> {
  for (const [index, candidate] of candidates.entries()) {
    if (isKnown(candidate)) continue;
    onAsk();
    // A gate that fails must never strand the tag: it is added as if confirmed.
    const confirmed = await confirmAdd(candidate).catch(() => true);
    if (!confirmed) return candidates.slice(index);
    onAccept(candidate);
  }
  return [];
}

interface ConfirmedCommitOptions {
  value: string[];
  onChange: (tags: string[]) => void;
  onBusyChange: ((busy: boolean, leftOut: boolean) => void) | undefined;
  /** Puts refused candidates back in the field. */
  giveBack: (refused: readonly string[]) => void;
}

async function runCommit(
  latest: RefObject<ConfirmedCommitOptions>,
  confirmAdd: (candidate: string) => Promise<boolean>,
  candidates: readonly string[],
): Promise<void> {
  const { onBusyChange } = latest.current;
  let asked = false;
  let leftOut = true;
  try {
    const refused = await confirmInOrder({
      candidates,
      isKnown: (candidate) =>
        latest.current.value.some((t) => sameTag(t, candidate)),
      confirmAdd,
      onAsk: () => {
        if (asked) return;
        asked = true;
        onBusyChange?.(true, false);
      },
      onAccept: (candidate) => {
        const next = addTag(latest.current.value, candidate);
        // A queued commit may run before the host re-renders with this value.
        latest.current = { ...latest.current, value: next };
        latest.current.onChange(next);
      },
    });
    leftOut = refused.length > 0;
    if (leftOut) latest.current.giveBack(refused);
  } finally {
    if (asked) onBusyChange?.(false, leftOut);
  }
}

/**
 * Adds candidates one at a time in typed order, each awaiting `confirmAdd`, and stops at the first
 * refused one. Commits queue behind each other so two dialogs never race; an idle queue starts at
 * once, so the field reports busy within the event that committed.
 */
export function useConfirmedCommit(options: ConfirmedCommitOptions) {
  const latest = useRef(options);
  const tail = useRef<Promise<void> | null>(null);
  useEffect(() => {
    latest.current = options;
  });

  return (
    confirmAdd: (candidate: string) => Promise<boolean>,
    candidates: readonly string[],
  ) => {
    const run = () => runCommit(latest, confirmAdd, candidates);
    const next = tail.current === null ? run() : tail.current.then(run, run);
    tail.current = next;
    next
      .catch((error: unknown) => {
        console.error(error);
      })
      .finally(() => {
        if (tail.current === next) tail.current = null;
      });
  };
}
