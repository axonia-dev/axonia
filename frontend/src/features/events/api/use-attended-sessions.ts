import { useInfiniteQuery } from "@tanstack/react-query";

import { httpEventsGateway } from "@/features/events/adapters/http-events-gateway";
import { attendedKeys } from "@/features/events/api/query-keys";
import type { AttendedSession } from "@/features/events/domain/attended-session";
import type { Page } from "@/lib/page";

const gateway = httpEventsGateway;

const PAGE_SIZE = 20;

/** The held sessions the reader attended, newest first: in one community, or everywhere. */
export function useAttendedSessions(community: string | undefined) {
  return useInfiniteQuery({
    queryKey: attendedKeys.scope(community ?? null),
    initialPageParam: 0,
    queryFn: ({ pageParam }) =>
      gateway.listAttendedSessions({
        ...(community === undefined ? {} : { community }),
        page: pageParam,
        size: PAGE_SIZE,
      }),
    getNextPageParam: (last: Page<AttendedSession>, pages) =>
      pages.length * PAGE_SIZE < last.totalElements ? pages.length : undefined,
  });
}
