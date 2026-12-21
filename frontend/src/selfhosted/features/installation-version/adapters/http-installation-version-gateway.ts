import { z } from "zod";

import { apiFetch } from "@/lib/api-client";
import {
  type InstallationVersionGateway,
  installationVersionSchema,
} from "@/selfhosted/features/installation-version/domain/installation-version";

const PATH = "/axonia/installation/version";
const SERVED_BUILD = "/version.json";

const servedBuildSchema = z.object({ version: z.string().nullable() });

export const httpInstallationVersionGateway: InstallationVersionGateway = {
  async read() {
    return installationVersionSchema.parse(await apiFetch<unknown>(PATH));
  },

  async servedBuild() {
    const response = await fetch(SERVED_BUILD, { cache: "no-store" });
    if (!response.ok) {
      return { version: null };
    }
    const { version } = servedBuildSchema.parse(await response.json());
    return { version };
  },
};
