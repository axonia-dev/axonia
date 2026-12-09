import { useQueryClient } from "@tanstack/react-query";
import {
  type ReactNode,
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";

import { NewTagDialog } from "@/components/patterns/NewTagDialog";
import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";
import { expertiseKeys } from "@/features/expertise/api/query-keys";

const gateway = httpExpertiseGateway;
const LOOKUP_TIMEOUT_MS = 3000;

async function withTimeout<T>(promise: Promise<T>, ms: number): Promise<T> {
  let timer: ReturnType<typeof setTimeout> | undefined;
  const timeout = new Promise<never>((_, reject) => {
    timer = setTimeout(() => reject(new Error("tag lookup timed out")), ms);
  });
  try {
    return await Promise.race([promise, timeout]);
  } finally {
    clearTimeout(timer);
  }
}

/** Answers every call it holds with false once its owner is gone, so no caller waits forever. */
function usePendingAnswer() {
  const settle = useRef<((confirmed: boolean) => void) | null>(null);
  const mounted = useRef(false);
  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
      settle.current?.(false);
      settle.current = null;
    };
  }, []);

  const wait = useCallback(
    (onWait: () => void) =>
      new Promise<boolean>((resolve) => {
        if (!mounted.current) {
          resolve(false);
          return;
        }
        settle.current = resolve;
        onWait();
      }),
    [],
  );
  const answer = useCallback((confirmed: boolean) => {
    settle.current?.(confirmed);
    settle.current = null;
  }, []);
  return useMemo(() => ({ wait, answer }), [wait, answer]);
}

export function useNewTagConfirmation(slug: string): {
  confirmAdd: (candidate: string) => Promise<boolean>;
  dialog: ReactNode;
} {
  const queryClient = useQueryClient();
  const [isOpen, setOpen] = useState(false);
  const [candidate, setCandidate] = useState("");
  const pending = usePendingAnswer();
  const tail = useRef<Promise<unknown>>(Promise.resolve());

  const resolveWith = (confirmed: boolean) => {
    pending.answer(confirmed);
    setOpen(false);
  };

  const confirmOne = useCallback(
    async (text: string) => {
      const lookup = queryClient.query({
        queryKey: expertiseKeys.tagLookup(slug, text),
        queryFn: () => gateway.tagLookup(slug, text),
        staleTime: 0,
        retry: false,
      });
      try {
        const { exists } = await withTimeout(lookup, LOOKUP_TIMEOUT_MS);
        if (exists) return true;
      } catch {
        return true;
      }
      return pending.wait(() => {
        setCandidate(text);
        setOpen(true);
      });
    },
    [queryClient, slug, pending],
  );

  // One dialog serves every caller, so overlapping calls take turns rather than replace each other.
  const confirmAdd = useCallback(
    (text: string) => {
      const run = () => confirmOne(text);
      // A failed turn must not stop the ones queued behind it.
      const answer = tail.current.then(run, run);
      tail.current = answer;
      return answer;
    },
    [confirmOne],
  );

  const dialog = (
    <NewTagDialog
      isOpen={isOpen}
      candidate={candidate}
      onCancel={() => resolveWith(false)}
      onAdd={() => resolveWith(true)}
    />
  );

  return { confirmAdd, dialog };
}
