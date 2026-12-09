import { useQuery } from "@tanstack/react-query";
import { useState } from "react";

import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";
import { expertiseKeys } from "@/features/expertise/api/query-keys";
import { useDebouncedValue } from "@/lib/use-debounced-value";

const gateway = httpExpertiseGateway;
const DEBOUNCE_MS = 200;
const NO_MATCHES: readonly string[] = [];

/** The client's copy of the server's TagNormalizer, used only to narrow rows already answered. */
function tagForm(raw: string): string {
  return raw
    .toLowerCase()
    .normalize("NFD")
    .replaceAll(/[^ -~]/g, "")
    .replaceAll(/[^a-z0-9]+/g, "-")
    .replaceAll(/^-|-$/g, "");
}

function stillMatching(
  rows: readonly string[],
  text: string,
): readonly string[] {
  const form = tagForm(text);
  if (form === "") return NO_MATCHES;
  return rows.filter((row) => row.includes(form));
}

/**
 * Rows for the typed text. Until the text's own answer arrives, the last answer's rows that still
 * contain it stand in, so the list narrows while typing instead of closing and reopening.
 */
export function useTagLookup(
  slug: string,
  text: string,
): { matches: readonly string[] } {
  const typed = text.trim();
  const q = useDebouncedValue(typed, DEBOUNCE_MS);
  const { data } = useQuery({
    queryKey: expertiseKeys.tagLookup(slug, q),
    queryFn: () => gateway.tagLookup(slug, q),
    enabled: q !== "",
  });
  const [lastAnswer, setLastAnswer] = useState<readonly string[]>(NO_MATCHES);
  if (data !== undefined && data.matches !== lastAnswer) {
    setLastAnswer(data.matches);
  }

  if (data !== undefined && q === typed) return { matches: data.matches };
  return { matches: stillMatching(data?.matches ?? lastAnswer, typed) };
}
