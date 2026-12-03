import { useQuery } from "@tanstack/react-query";

import { httpEventsGateway } from "@/features/events/adapters/http-events-gateway";
import { sessionKeys } from "@/features/events/api/query-keys";

const gateway = httpEventsGateway;

const GOING_PAGE_SIZE = 100;

async function everyoneGoing(sessionId: number): Promise<string[]> {
  const first = await gateway.listAttendance(sessionId, {
    page: 0,
    size: GOING_PAGE_SIZE,
  });
  const rest = await Promise.all(
    Array.from({ length: Math.max(first.totalPages - 1, 0) }, (_, index) =>
      gateway.listAttendance(sessionId, {
        page: index + 1,
        size: GOING_PAGE_SIZE,
      }),
    ),
  );
  return [first, ...rest].flatMap((page) =>
    page.content.map((row) => row.userId),
  );
}

/** The ids of everybody who said "I'm going" to a session, read page by page. */
export function useGoing(sessionId: number) {
  return useQuery({
    queryKey: sessionKeys.attendance(sessionId),
    queryFn: () => everyoneGoing(sessionId),
  });
}
