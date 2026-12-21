import type { Page } from "@playwright/test";

import { CURRENT, RUNNING } from "../installation-version-answers";

function json(body: unknown) {
  return {
    status: 200,
    contentType: "application/json",
    body: JSON.stringify(body),
  };
}

/** The installation's version and what the edge serves. Registered after the shell, so it answers first. */
export async function stubInstallationVersion(
  page: Page,
  answer: object = CURRENT,
): Promise<void> {
  await page.route("**/axonia/installation/version", (route) =>
    route.fulfill(json(answer)),
  );
  await page.route("**/version.json", (route) =>
    route.fulfill(
      json({ version: RUNNING.version, revision: RUNNING.revision }),
    ),
  );
}
