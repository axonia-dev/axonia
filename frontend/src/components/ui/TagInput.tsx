import { useEffect, useId, useRef, useState } from "react";
import { Input, Label, TextField } from "react-aria-components";

import { isEnterOnTypedText } from "@/components/ui/combobox-enter";
import {
  addTag,
  joinCandidates,
  sameTag,
  splitCandidates,
  useConfirmedCommit,
} from "@/components/ui/tag-input-commit";
import { TagInputChips } from "@/components/ui/TagInputChips";
import { TagInputSuggestions } from "@/components/ui/TagInputSuggestions";
import { cn } from "@/lib/cn";

export interface TagInputProps {
  label: string;
  value: string[];
  onChange: (tags: string[]) => void;
  placeholder?: string;
  /** Replaces the generic hint below the field, when the field needs to explain itself. */
  description?: string;
  /** Rejects a candidate entry with a message shown below the field; null accepts it. */
  validate?: (candidate: string) => string | null;
  /** Reports rejection-state transitions so a parent can hold back submission. */
  onErrorChange?: (error: string | null) => void;
  /** Entries the value always carries, drawn first behind a lock and never removable. */
  lockedTags?: readonly string[];
  /** Known entries offered as add chips for as long as the value does not name them. */
  suggestedTags?: readonly string[];
  /** Characters that commit the typed text and split a pasted list. Defaults to a comma. */
  separators?: readonly string[];
  /** Rows for a list under the field; any the value or a locked tag already names is left out. */
  suggestions?: readonly string[];
  /** Every change of the typed text, and an empty text once a commit takes it. */
  onQueryChange?: (text: string) => void;
  /** Asked about each typed candidate not already a chip, in order; false stops and gives it back. */
  confirmAdd?: (candidate: string) => Promise<boolean>;
  /**
   * True from the first confirmation a commit asks for until that commit settles; on settling,
   * `leftOut` tells whether a candidate stayed out (refused and given back, or failed).
   */
  onBusyChange?: (busy: boolean, leftOut: boolean) => void;
}

/**
 * The input shares the bordered box with the chips rather than nesting a second bordered field
 * inside it, and fills its lane so a placeholder is never clipped. The box itself carries the
 * border and the focus ring (focus-within on the container).
 */
const inputClass =
  "block w-full bg-transparent px-1.5 py-0.5 text-sm text-foreground outline-none placeholder:text-muted-foreground";

const DEFAULT_SEPARATORS: readonly string[] = [","];

const NONE: readonly string[] = [];

export function TagInput({
  label,
  value,
  onChange,
  placeholder,
  description,
  validate,
  onErrorChange,
  lockedTags = NONE,
  suggestedTags = NONE,
  separators = DEFAULT_SEPARATORS,
  suggestions,
  onQueryChange,
  confirmAdd,
  onBusyChange,
}: Readonly<TagInputProps>) {
  const [inputValue, setInputValue] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [committing, setCommitting] = useState(false);
  const [givenBack, setGivenBack] = useState(0);
  const errorId = useId();
  const boxRef = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);

  // Runs once the give-back has rendered, so a closing dialog no longer holds focus.
  useEffect(() => {
    if (givenBack > 0) inputRef.current?.focus();
  }, [givenBack]);

  const known = [...lockedTags, ...value];
  const isKnown = (tag: string) => known.some((t) => sameTag(t, tag));
  const missing = suggestedTags.filter((tag) => !isKnown(tag));

  function changeText(next: string) {
    setInputValue(next);
    onQueryChange?.(next);
  }

  const commitConfirmed = useConfirmedCommit({
    value,
    onChange,
    onBusyChange: (busy, leftOut) => {
      setCommitting(busy);
      onBusyChange?.(busy, leftOut);
    },
    // The hook calls the latest render's giveBack, so inputValue is the text typed meanwhile.
    giveBack: (refused) => {
      changeText(joinCandidates([...refused, inputValue], separators));
      setGivenBack((count) => count + 1);
    },
  });

  function updateError(next: string | null) {
    setError(next);
    onErrorChange?.(next);
  }

  function firstRejection(candidates: string[]): string | null {
    if (validate === undefined) return null;
    for (const candidate of candidates) {
      const message = validate(candidate);
      if (message !== null) return message;
    }
    return null;
  }

  function commitCurrentInput(raw: string) {
    // A locked entry is already in what gets submitted, so typing its name is a no-op rather than
    // a second chip beside the locked one saying the same thing.
    const candidates = splitCandidates(raw, separators).filter(
      (candidate) => !lockedTags.some((t) => sameTag(t, candidate)),
    );
    const rejection = firstRejection(candidates);
    if (rejection !== null) {
      updateError(rejection);
      return;
    }
    changeText("");
    if (confirmAdd !== undefined) {
      commitConfirmed(confirmAdd, candidates);
      return;
    }
    const next = candidates.reduce(addTag, value);
    if (next !== value) onChange(next);
  }

  function handleInputChange(next: string) {
    changeText(next);
    updateError(null);
  }

  function handleKeyDown(e: React.KeyboardEvent<HTMLElement>) {
    if (isEnterOnTypedText(e) || separators.includes(e.key)) {
      e.preventDefault();
      commitCurrentInput(inputValue);
    } else if (e.key === "Backspace" && inputValue === "") {
      removeLastTag();
    }
  }

  function removeLastTag() {
    // While a commit is pending the empty text is not the end of the value, so nothing goes.
    if (committing || value.length === 0) return;
    updateError(null);
    onChange(value.slice(0, -1));
  }

  function handleBlur() {
    if (inputValue.trim() !== "") {
      commitCurrentInput(inputValue);
    }
  }

  function removeTag(tag: string) {
    updateError(null);
    onChange(value.filter((t) => t !== tag));
  }

  function addSuggestion(tag: string) {
    updateError(null);
    onChange(addTag(value, tag));
  }

  function pickRow(tag: string) {
    addSuggestion(tag);
    changeText("");
  }

  // The lane is wide enough for its own placeholder, so a hint is never clipped. Without one there
  // is nothing to protect, and a wide lane only pushes itself onto a second row below chips that
  // would otherwise have left it room.
  const laneClass = cn(
    "flex-1",
    placeholder === undefined ? "min-w-24" : "min-w-48",
  );
  const describedBy = error === null ? undefined : errorId;
  const placeholderProps = placeholder === undefined ? {} : { placeholder };

  return (
    <div className="flex flex-col gap-1">
      <span className="text-foreground text-sm font-medium">{label}</span>
      <div
        ref={boxRef}
        aria-busy={committing || undefined}
        className="border-border bg-surface focus-within:ring-focus-ring flex flex-wrap gap-1.5 rounded-md border p-1.5 focus-within:ring-2"
      >
        <TagInputChips
          lockedTags={lockedTags}
          value={value}
          missing={missing}
          onRemove={removeTag}
          onAdd={addSuggestion}
        />
        {suggestions === undefined ? (
          <TextField
            value={inputValue}
            onChange={handleInputChange}
            isInvalid={error !== null}
            className={laneClass}
          >
            <Label className="sr-only">{label}</Label>
            <Input
              ref={inputRef}
              onKeyDown={handleKeyDown}
              onBlur={handleBlur}
              aria-describedby={describedBy}
              {...placeholderProps}
              className={inputClass}
            />
          </TextField>
        ) : (
          <TagInputSuggestions
            label={label}
            text={inputValue}
            rows={suggestions.filter((row) => !isKnown(row))}
            onTextChange={handleInputChange}
            onPick={pickRow}
            onKeyDown={handleKeyDown}
            onBlur={handleBlur}
            boxRef={boxRef}
            inputRef={inputRef}
            inputClassName={inputClass}
            className={laneClass}
            placeholder={placeholder}
            describedBy={describedBy}
            isInvalid={error !== null}
          />
        )}
      </div>
      <FieldHint error={error} errorId={errorId} description={description} />
    </div>
  );
}

function FieldHint({
  error,
  errorId,
  description = "Press Enter or comma to add a tag",
}: Readonly<{
  error: string | null;
  errorId: string;
  description: string | undefined;
}>) {
  return error === null ? (
    <p className="text-muted-foreground text-xs">{description}</p>
  ) : (
    <p id={errorId} role="alert" className="text-danger text-xs">
      {error}
    </p>
  );
}
