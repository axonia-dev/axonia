import type { HealthSnapshot } from "@/features/health/domain/health";
import {
  dayMonth,
  wholeDaysBetween,
  windowDaysOf,
} from "@/features/health/domain/window";
import { Fact, Facts, Panel, SubLabel } from "@/features/health/ui/Panel";
import { SessionTimeline } from "@/features/health/ui/SessionTimeline";
import { TrendNote } from "@/features/health/ui/TrendNote";
import { plural, pluralWord } from "@/lib/plural";

/**
 * The median gap when the window has one; otherwise how long the community has been quiet, read
 * from the snapshot's own instant so the page never reads the clock. A community that never held
 * a session has no such figure.
 */
function GapFact({ snapshot }: Readonly<{ snapshot: HealthSnapshot }>) {
  const { medianGapDays, lastHeldAt } = snapshot.cadence;
  if (medianGapDays !== null) {
    return (
      <Fact
        value={
          medianGapDays === 0 ? "Under a day" : plural(medianGapDays, "day")
        }
        caption="typical gap between sessions"
      />
    );
  }
  if (lastHeldAt === null) return null;
  return (
    <Fact
      value={plural(wholeDaysBetween(lastHeldAt, snapshot.generatedAt), "day")}
      caption="since the last session"
    />
  );
}

function NextFact({
  nextSessionAt,
}: Readonly<{ nextSessionAt: string | null }>) {
  if (nextSessionAt === null) {
    return <Fact value="None" caption="scheduled" muted />;
  }
  return (
    <Fact value={dayMonth(Date.parse(nextSessionAt))} caption="next session" />
  );
}

/** Shown only when some held session's presence is unknown, so a low count never reads as an empty room. */
function UnrecordedNote({ sessions }: Readonly<{ sessions: number }>) {
  if (sessions === 0) return null;
  return (
    <p className="text-muted-foreground mt-3 text-xs">
      Audience not recorded for {plural(sessions, "session")}
    </p>
  );
}

export function AlivePanel({
  snapshot,
}: Readonly<{ snapshot: HealthSnapshot }>) {
  const {
    cadence,
    membershipGrowth,
    engagement,
    interest,
    attendance,
    people,
  } = snapshot;
  return (
    <Panel
      id="alive"
      title="Is it alive"
      status={cadence.status}
      snapshot={snapshot}
    >
      <Facts>
        <GapFact snapshot={snapshot} />
        <NextFact nextSessionAt={cadence.nextSessionAt} />
      </Facts>
      <SubLabel
        start="Sessions"
        end={`${windowDaysOf(snapshot.window)} days`}
      />
      <SessionTimeline
        heldSessionDates={snapshot.heldSessionDates}
        nextSessionAt={cadence.nextSessionAt}
        windowId={snapshot.window}
        generatedAt={snapshot.generatedAt}
      />
      <Facts>
        <Fact
          small
          value={membershipGrowth.joins}
          trend={
            <TrendNote
              current={membershipGrowth.joins}
              trend={membershipGrowth.trend}
            />
          }
          caption={pluralWord(membershipGrowth.joins, "new member")}
        />
        <Fact
          small
          value={engagement.loves}
          trend={
            <TrendNote current={engagement.loves} trend={engagement.trend} />
          }
          caption={`${pluralWord(engagement.loves, "love")} given`}
        />
        <Fact
          small
          value={interest.people}
          trend={<TrendNote current={interest.people} trend={interest.trend} />}
          caption="said they would go"
        />
        <Fact
          small
          value={attendance.attended}
          trend={
            <TrendNote current={attendance.attended} trend={attendance.trend} />
          }
          caption="attended"
        />
      </Facts>
      <UnrecordedNote sessions={people.unrecordedSessions} />
    </Panel>
  );
}
