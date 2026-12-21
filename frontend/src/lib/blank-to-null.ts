/** A build variable as the build reads it: trimmed, and null when unset or blank. */
export function blankToNull(value: string | undefined): string | null {
  const trimmed = value?.trim() ?? "";
  return trimmed === "" ? null : trimmed;
}
