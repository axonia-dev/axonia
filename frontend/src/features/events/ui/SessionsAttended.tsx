import { Link, useParams } from "react-router-dom";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { Button } from "@/components/ui/Button";
import type { useAttendedSessions } from "@/features/events/api/use-attended-sessions";
import type { AttendedSession } from "@/features/events/domain/attended-session";
import { declaredOn } from "@/lib/declared-on";
import { failedToLoad } from "@/lib/failed-to-load";

function Heading({ total }: Readonly<{ total: number | null }>) {
  return (
    <h2 className="font-display text-foreground text-base font-semibold">
      Sessions attended
      {total !== null && (
        <span className="text-muted-foreground ms-2 font-normal tabular-nums">
          {total}
        </span>
      )}
    </h2>
  );
}

function Row({
  session,
  scoped,
}: Readonly<{ session: AttendedSession; scoped: boolean }>) {
  const when = declaredOn(session.scheduledAt);
  return (
    <li className="border-border bg-surface flex flex-wrap items-baseline justify-between gap-x-3 gap-y-0.5 rounded-lg border px-3 py-2">
      <Link
        to={`/communities/${session.communitySlug}/sessions/${session.sessionId}`}
        className="text-foreground hover:text-primary-ink min-w-0 truncate text-sm font-medium"
      >
        {session.title}
      </Link>
      <span className="text-muted-foreground shrink-0 text-xs">
        {scoped ? when : `${session.communityName} · ${when}`}
      </span>
    </li>
  );
}

const FAILED = "Could not load the sessions attended.";

interface Props {
  attended: ReturnType<typeof useAttendedSessions>;
  /** The screen already offers one "Try again" that asks for this read too. */
  retryShownElsewhere: boolean;
}

/**
 * The held sessions the member was recorded as present at, newest first: in the community the page
 * sits in, or everywhere on the global page. A plain record, never counted against anyone.
 */
export function SessionsAttended({
  attended,
  retryShownElsewhere,
}: Readonly<Props>) {
  const { slug } = useParams();
  if (failedToLoad(attended)) {
    return (
      <section className="flex flex-col gap-3">
        <Heading total={null} />
        {retryShownElsewhere ? (
          <p role="alert" className="text-danger text-sm">
            {FAILED}
          </p>
        ) : (
          <LoadFailed inline message={FAILED} query={attended} />
        )}
      </section>
    );
  }
  const pages = attended.data?.pages ?? [];
  const total = pages[0]?.totalElements ?? 0;
  if (total === 0) return null;
  return (
    <section className="flex flex-col gap-3">
      <Heading total={total} />
      <ul className="flex flex-col gap-2">
        {pages
          .flatMap((page) => page.content)
          .map((session) => (
            <Row
              key={session.sessionId}
              session={session}
              scoped={slug !== undefined}
            />
          ))}
      </ul>
      {attended.hasNextPage && (
        <Button
          variant="outline"
          size="sm"
          className="self-center"
          isPending={attended.isFetchingNextPage}
          onPress={() => void attended.fetchNextPage()}
        >
          Show more
        </Button>
      )}
    </section>
  );
}
