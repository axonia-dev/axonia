import { attendedSessionSchema } from "@/features/events/domain/attended-session";
import type { EventsGateway } from "@/features/events/domain/events-gateway";
import { apiFetch } from "@/lib/api-client";
import { pageSchema } from "@/lib/page";
import { buildQuery as query } from "@/lib/query";

const attendedPageSchema = pageSchema(attendedSessionSchema);

export const attendedEndpoints: Pick<EventsGateway, "listAttendedSessions"> = {
  async listAttendedSessions(params) {
    const data = await apiFetch<unknown>(
      `/axonia/sessions/attended/me${query({ ...params })}`,
    );
    return attendedPageSchema.parse(data);
  },
};
