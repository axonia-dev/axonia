import { MemberAvatar } from "@/components/patterns/MemberAvatar";
import type { AudiencePerson } from "@/features/events/domain/audience";
import type { Session } from "@/features/events/domain/session";
import { useUsers } from "@/features/identity/api/use-users";
import { plural } from "@/lib/plural";
import { userHue } from "@/lib/user-hue";

function AudiencePeople({
  people,
}: Readonly<{ people: readonly AudiencePerson[] }>) {
  const directory = useUsers(people.map((person) => person.userId)).data ?? {};
  return (
    <ul className="flex flex-wrap gap-x-3 gap-y-1.5">
      {people.map((person) => (
        <li
          key={person.userId}
          className="text-foreground flex min-w-0 items-center gap-1.5 text-sm"
        >
          <MemberAvatar
            name={person.name}
            hue={userHue(person.userId)}
            subject={person.userId}
            src={directory[person.userId]?.avatarUrl ?? null}
            shape="circle"
            className="size-6 text-[0.625rem]"
          />
          <span className="truncate">{person.name}</span>
        </li>
      ))}
    </ul>
  );
}

/**
 * The named audience of a held session, for a reader the server let see it. Everyone else gets
 * `people: null` and only the count in the facts strip.
 */
export function SessionAudience({ session }: Readonly<{ session: Session }>) {
  const { recorded, people, guests } = session.audience;
  const guestCount = guests ?? 0;
  if (!recorded || people === null || people.length + guestCount === 0) {
    return null;
  }
  return (
    <section aria-label="Audience" className="flex flex-col gap-2">
      <h3 className="text-foreground text-sm font-medium">Audience</h3>
      {people.length > 0 && <AudiencePeople people={people} />}
      {guestCount > 0 && (
        <p className="text-muted-foreground text-xs">
          {plural(guestCount, "guest")}
        </p>
      )}
    </section>
  );
}
