import { screen } from "@testing-library/react";
import type userEvent from "@testing-library/user-event";

type User = ReturnType<typeof userEvent.setup>;

/**
 * Fills a `DateTimePicker`'s segments the way an organizer does: a digit at a time, letting each
 * filled segment hand over to the next. Shared by every form that mounts the control, because a
 * near-copy per test file is how two of them come to disagree about what "typed 18:00" means.
 *
 * The hour goes in as typed, on the 24-hour clock the field renders whatever the locale.
 */
export async function typeDateTime(user: User, date: string, time: string) {
  const [year, month, day] = date.split("-");
  await user.click(screen.getByRole("spinbutton", { name: /month/i }));
  await user.keyboard(`${month}${day}${year}`);
  const [hours, minutes] = time.split(":");
  await user.click(screen.getByRole("spinbutton", { name: /hour/i }));
  await user.keyboard(`${hours}${minutes}`);
}
