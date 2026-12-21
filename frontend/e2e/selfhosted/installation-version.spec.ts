import { expect, type Page, test } from "@playwright/test";

import {
  BEHIND,
  RELEASE_URL,
  UNREACHABLE,
} from "../installation-version-answers";
import { stubInstallationVersion } from "./installation-version-stub";
import { signedInShell } from "./shell";

async function openAbout(page: Page): Promise<void> {
  await page.getByRole("button", { name: "Account" }).first().click();
  await page.getByRole("menuitem", { name: /Self-hosted/ }).click();
}

test("behind shows only a colour in the menu, and the update in the dialog", async ({
  page,
}) => {
  // given
  await signedInShell(page);
  await stubInstallationVersion(page, BEHIND);
  await page.goto("/communities");

  // when
  await page.getByRole("button", { name: "Account" }).first().click();
  const row = page.getByRole("menuitem", { name: /Self-hosted/ });

  // then
  await expect(row).toHaveAccessibleName(/Update available/);
  expect(
    await row.evaluate((element) => {
      const copy = element.cloneNode(true) as HTMLElement;
      copy.querySelectorAll(".sr-only").forEach((hidden) => hidden.remove());
      return copy.textContent;
    }),
  ).toBe("Self-hostedv0.7.0");
  await row.click();
  const dialog = page.getByRole("dialog", { name: "About axonia" });
  await expect(dialog.getByText("0.9.1", { exact: true })).toBeVisible();
  await expect(dialog.getByText("3 releases ahead")).toBeVisible();
  await expect(
    dialog.getByRole("link", { name: "What’s new" }),
  ).toHaveAttribute("href", RELEASE_URL);
});

test("unreachable shows the reason", async ({ page }) => {
  // given
  await signedInShell(page);
  await stubInstallationVersion(page, UNREACHABLE);
  await page.goto("/communities");

  // when
  await openAbout(page);

  // then
  const dialog = page.getByRole("dialog", { name: "About axonia" });
  await expect(dialog.getByText("Update check unavailable")).toBeVisible();
  await expect(
    dialog.getByText("github.com unreachable from the server"),
  ).toBeVisible();
});

test("copy diagnostics puts the version on the clipboard", async ({
  page,
  context,
}) => {
  // given
  await context.grantPermissions(["clipboard-read", "clipboard-write"]);
  await signedInShell(page);
  await page.goto("/communities");
  await openAbout(page);

  // when
  await page.getByRole("button", { name: "Copy diagnostics" }).click();

  // then
  await expect(
    page.getByRole("button", { name: "Copy diagnostics" }),
  ).toHaveText("Copied");
  const copied = await page.evaluate(() => navigator.clipboard.readText());
  expect(copied).toContain("server 0.7.0");
  expect(copied).toContain("update current, latest 0.7.0, checked");
  expect(copied).not.toContain("releases ahead");
});

test("closing the dialog gives focus back to the account menu", async ({
  page,
}) => {
  // given
  await signedInShell(page);
  await page.goto("/communities");
  await openAbout(page);
  await expect(
    page.getByRole("dialog", { name: "About axonia" }),
  ).toBeVisible();

  // when
  await page.keyboard.press("Escape");

  // then
  await expect(page.getByRole("dialog", { name: "About axonia" })).toBeHidden();
  await expect(
    page.getByRole("button", { name: "Account" }).first(),
  ).toBeFocused();
});
