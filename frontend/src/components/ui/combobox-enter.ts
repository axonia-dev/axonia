import type { KeyboardEvent } from "react";

function confirmsComposition(event: KeyboardEvent): boolean {
  return (
    event.nativeEvent.isComposing ||
    // eslint-disable-next-line sonarjs/deprecation -- Safari confirms a composition with isComposing false, flagged only by keyCode 229
    event.nativeEvent.keyCode === 229
  );
}

/** Enter on the field itself, not on a suggestion the arrow keys moved to, nor one confirming an IME composition. */
export function isEnterOnTypedText(event: KeyboardEvent): boolean {
  return (
    event.key === "Enter" &&
    !confirmsComposition(event) &&
    event.target instanceof HTMLInputElement &&
    !event.target.hasAttribute("aria-activedescendant")
  );
}
