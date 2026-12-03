import { X } from "lucide-react";
import { useId, useState } from "react";
import {
  Dialog as AriaDialog,
  DialogTrigger,
  Popover,
} from "react-aria-components";

import { Button } from "@/components/ui/Button";
import { IconButton } from "@/components/ui/IconButton";
import { NumberField } from "@/components/ui/NumberField";
import { useGoing } from "@/features/events/api/use-going";
import { suggestedAudience } from "@/features/events/domain/audience";
import type { Session } from "@/features/events/domain/session";
import { distinctPresenters } from "@/features/events/domain/session";
import { PeoplePickerPanel } from "@/features/events/ui/PeoplePickerPopover";
import {
  type AudienceDraft,
  audienceProblem,
  guestCount,
  presentPeople,
} from "@/features/events/ui/use-audience-draft";
import { useUsers } from "@/features/identity/api/use-users";

function useAudienceNames(session: Session, ids: string[]) {
  const directory = new Map(Object.entries(useUsers(ids).data ?? {}));
  const stored = new Map(
    (session.audience.people ?? []).map((person) => [
      person.userId,
      person.name,
    ]),
  );
  return (id: string) =>
    directory.get(id)?.displayName ?? stored.get(id) ?? "Member";
}

interface NotRecordedProps {
  session: Session;
  onStart: (draft: AudienceDraft) => void;
}

function NotRecorded({ session, onStart }: Readonly<NotRecordedProps>) {
  const going = useGoing(session.id);
  function start() {
    onStart({
      people: suggestedAudience(distinctPresenters(session), going.data ?? []),
      guests: "0",
    });
  }
  return (
    <>
      <div className="flex items-center justify-between gap-3">
        <p className="text-muted-foreground text-sm">Not recorded</p>
        <Button
          variant="secondary"
          size="sm"
          isDisabled={going.isPending}
          onPress={start}
        >
          Record audience
        </Button>
      </div>
      {going.isError && (
        <p className="text-muted-foreground text-xs">
          Could not load who said they would go. The suggestion lists the
          presenters only.
        </p>
      )}
    </>
  );
}

/** Recorded, but this reader was given the count alone: never offered as a fresh recording. */
function RecordedUnnamed({ attended }: Readonly<{ attended: number }>) {
  return (
    <p className="text-muted-foreground text-sm">
      {attended} attended. Names not available.
    </p>
  );
}

function PresenterChip({ name }: Readonly<{ name: string }>) {
  return (
    <li className="bg-surface-sunken border-border text-foreground inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-xs">
      <span className="max-w-40 truncate">{name}</span>
      <span className="text-muted-foreground">Presenter</span>
    </li>
  );
}

function PersonChip({
  name,
  onRemove,
}: Readonly<{ name: string; onRemove: () => void }>) {
  return (
    <li className="bg-surface-sunken border-border text-foreground inline-flex items-center gap-0.5 rounded-full border py-0.5 ps-2.5 pe-0.5 text-xs">
      <span className="max-w-40 truncate">{name}</span>
      <IconButton label={`Remove ${name}`} onPress={onRemove}>
        <X />
      </IconButton>
    </li>
  );
}

const pickerPopoverClass =
  "border-border-strong bg-surface relative w-72 max-w-[calc(100vw-1.5rem)] overflow-y-auto overscroll-contain rounded-md border p-3 shadow-lg outline-none";

const PICKER_MAX_HEIGHT = 360;

interface AddPeopleProps {
  slug: string;
  present: string[];
  onAdd: (userId: string) => void;
}

/** Laid over the dialog rather than inside its form, so Enter in the search saves nothing and
 *  Escape closes the picker alone. */
function AddPeople({ slug, present, onAdd }: Readonly<AddPeopleProps>) {
  const [isOpen, setOpen] = useState(false);

  function pick(userId: string) {
    onAdd(userId);
    return Promise.resolve(true);
  }

  return (
    <DialogTrigger isOpen={isOpen} onOpenChange={setOpen}>
      <Button variant="ghost" size="sm">
        Add people
      </Button>
      <Popover
        placement="bottom start"
        maxHeight={PICKER_MAX_HEIGHT}
        className={pickerPopoverClass}
      >
        <AriaDialog aria-label="Add people" className="outline-none">
          <PeoplePickerPanel
            slug={slug}
            excludeUserIds={present}
            alreadyIn
            canPickOthers
            selfPending={false}
            otherPending={false}
            error={null}
            onPickSelf={() => Promise.resolve()}
            onPickOther={pick}
            onClose={() => setOpen(false)}
            focusSearchOnOpen
          />
        </AriaDialog>
      </Popover>
    </DialogTrigger>
  );
}

interface EditorProps {
  slug: string;
  session: Session;
  draft: AudienceDraft;
  onChange: (draft: AudienceDraft) => void;
}

function AudienceEditor({
  slug,
  session,
  draft,
  onChange,
}: Readonly<EditorProps>) {
  const presenters = distinctPresenters(session);
  const present = presentPeople(presenters, draft);
  const nameOf = useAudienceNames(session, present);
  const problem = audienceProblem(draft);
  const attended = present.length + (problem === null ? guestCount(draft) : 0);

  function remove(userId: string) {
    onChange({ ...draft, people: draft.people.filter((id) => id !== userId) });
  }

  function add(userId: string) {
    onChange({ ...draft, people: [...draft.people, userId] });
  }

  return (
    <>
      <p className="text-muted-foreground text-xs">{attended} attended</p>
      {present.length > 0 && (
        <ul aria-label="People present" className="flex flex-wrap gap-1.5">
          {present.map((userId) =>
            presenters.includes(userId) ? (
              <PresenterChip key={userId} name={nameOf(userId)} />
            ) : (
              <PersonChip
                key={userId}
                name={nameOf(userId)}
                onRemove={() => remove(userId)}
              />
            ),
          )}
        </ul>
      )}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <AddPeople slug={slug} present={present} onAdd={add} />
        <NumberField
          label="Guests not matched to anyone"
          unit="guests"
          value={draft.guests}
          onChange={(guests) => onChange({ ...draft, guests })}
          minValue={0}
          maxValue={9999}
          {...(problem === null ? {} : { errorMessage: problem })}
        />
      </div>
    </>
  );
}

interface Props {
  slug: string;
  session: Session;
  draft: AudienceDraft | null;
  onChange: (draft: AudienceDraft) => void;
}

function AudienceBody({ slug, session, draft, onChange }: Readonly<Props>) {
  if (draft !== null) {
    return (
      <AudienceEditor
        slug={slug}
        session={session}
        draft={draft}
        onChange={onChange}
      />
    );
  }
  if (session.audience.recorded) {
    return <RecordedUnnamed attended={session.audience.attendedCount ?? 0} />;
  }
  return <NotRecorded session={session} onStart={onChange} />;
}

/** Who was in the room: suggested from the presenters and "I'm going", confirmed by the organizer.
 *  Presenters are present by definition, so their chips stay and count. */
export function AudienceSection(props: Readonly<Props>) {
  const headingId = useId();
  return (
    <section aria-labelledby={headingId} className="flex flex-col gap-2">
      <h3 id={headingId} className="text-foreground text-sm font-medium">
        Audience
      </h3>
      <AudienceBody {...props} />
    </section>
  );
}
