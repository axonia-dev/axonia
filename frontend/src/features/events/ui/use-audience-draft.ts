import { useState } from "react";

import type {
  AudienceInput,
  SessionAudience,
} from "@/features/events/domain/audience";
import type { Session } from "@/features/events/domain/session";
import { distinctPresenters } from "@/features/events/domain/session";

/** The audience being edited. Guests stay a string, as a field passes through empty while typed. */
export interface AudienceDraft {
  people: string[];
  guests: string;
}

/** Null until an audience exists whose names this reader holds: there is nothing to edit before. */
function initialAudienceDraft(audience: SessionAudience): AudienceDraft | null {
  if (!audience.recorded || audience.people === null) return null;
  return {
    people: audience.people.map((person) => person.userId),
    guests: String(audience.guests ?? 0),
  };
}

export function guestCount(draft: AudienceDraft): number {
  return draft.guests === "" ? 0 : Number(draft.guests);
}

export function audienceProblem(draft: AudienceDraft | null): string | null {
  if (draft === null) return null;
  const guests = guestCount(draft);
  return Number.isInteger(guests) && guests >= 0
    ? null
    : "Guests must be a whole number, zero or more.";
}

/** The presenters first, always present, then everyone else the draft names, each once. */
export function presentPeople(
  presenters: readonly string[],
  draft: AudienceDraft,
): string[] {
  return [...new Set([...presenters, ...draft.people])];
}

/**
 * The follow-up's audience: what is shown, and what a save carries. A save carries it only once
 * the organizer started or changed it, so a note fix neither turns intent into fact nor writes
 * back an audience an agent replaced since the form opened.
 */
export function useAudienceDraft(session: Session) {
  const [draft, setDraft] = useState(() =>
    initialAudienceDraft(session.audience),
  );
  const [changed, setChanged] = useState(false);
  function change(next: AudienceDraft) {
    setDraft(next);
    setChanged(true);
  }
  const toSave: AudienceInput | undefined =
    changed && draft !== null
      ? {
          people: presentPeople(distinctPresenters(session), draft),
          guests: guestCount(draft),
        }
      : undefined;
  return { draft, change, toSave };
}
