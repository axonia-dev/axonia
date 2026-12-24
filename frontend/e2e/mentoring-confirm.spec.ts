import { expect, type Locator, type Page, test } from "@playwright/test";

import { SLUG, stubReads } from "./community-home";
import { journal, mentoringShell } from "./mentoring-phone-fixtures";

async function openJournal(browser: Page, shown: unknown) {
  await stubReads(browser, {
    ...mentoringShell,
    "/axonia/mentoring/pairings/11": shown,
  });
  await browser.goto(`/communities/${SLUG}/me/mentoring/11`);
}

async function openTopic(browser: Page) {
  await openJournal(browser, journal);
  await browser
    .getByRole("button", { name: /^Writing an RFC/ })
    .and(browser.locator("[aria-haspopup]"))
    .click();
}

/** Whether nothing clips or covers the element: its own corners are what a pointer there would hit. */
function whollyShown(target: Locator): Promise<boolean> {
  return target.evaluate((element) => {
    const { left, right, top, bottom } = element.getBoundingClientRect();
    const inset = 8;
    return [
      [left + inset, top + inset],
      [right - inset, top + inset],
      [left + inset, bottom - inset],
      [right - inset, bottom - inset],
    ].every(([x, y]) =>
      element.contains(document.elementFromPoint(x ?? 0, y ?? 0)),
    );
  });
}

async function openPostcard(browser: Page) {
  await openJournal(browser, {
    ...journal,
    pairing: { ...journal.pairing, myRole: "MENTEE" },
    wordsWritten: true,
    canWriteWords: true,
    myWords: "Thank you.",
  });
  await browser.getByRole("button", { name: "Open the postcard" }).click();
}

const PHONE = { width: 412, height: 892 };
const DESKTOP = { width: 1280, height: 720 };

for (const viewport of [DESKTOP, PHONE]) {
  test.describe(`at ${viewport.width}px`, () => {
    test.use({ viewport });

    test("removing a topic asks in full, over the topic's own dialog", async ({
      page: browser,
    }) => {
      // given
      await openTopic(browser);

      // when
      await browser.getByRole("button", { name: "Remove topic" }).click();

      // then
      const confirmation = browser.getByRole("alertdialog", {
        name: "Remove this topic?",
      });
      await expect.poll(() => whollyShown(confirmation)).toBe(true);

      // when
      await confirmation.getByRole("button", { name: "Cancel" }).click();

      // then
      await expect(confirmation).toBeHidden();
      await expect(
        browser.getByRole("dialog", { name: "Writing an RFC" }),
      ).toBeVisible();
      await expect(
        browser.getByRole("button", { name: "Remove topic" }),
      ).toBeFocused();
    });

    test("taking a postcard back asks in full, over the postcard", async ({
      page: browser,
    }) => {
      // given
      await openPostcard(browser);

      // when
      await browser.getByRole("button", { name: "Take back" }).click();

      // then
      const confirmation = browser.getByRole("alertdialog", {
        name: "Take this postcard back?",
      });
      await expect.poll(() => whollyShown(confirmation)).toBe(true);
    });
  });
}
