import {
  type KeyboardEvent,
  type RefObject,
  useContext,
  useEffect,
  useRef,
} from "react";
import {
  ComboBox as AriaComboBox,
  ComboBoxStateContext,
  Group,
  Input,
  Label,
  Popover,
} from "react-aria-components";

import { ComboBoxSuggestions } from "@/components/ui/ComboBoxSuggestions";

interface TagInputSuggestionsProps {
  label: string;
  text: string;
  /** Rows to offer, already free of every tag the field holds. */
  rows: readonly string[];
  onTextChange: (text: string) => void;
  onPick: (tag: string) => void;
  onKeyDown: (event: KeyboardEvent<HTMLElement>) => void;
  onBlur: () => void;
  /** The chip box: the list opens under it and takes its width. */
  boxRef: RefObject<HTMLDivElement | null>;
  inputRef: RefObject<HTMLInputElement | null>;
  inputClassName: string;
  className: string;
  placeholder: string | undefined;
  describedBy: string | undefined;
  isInvalid: boolean;
}

const popoverClass =
  "relative w-[var(--trigger-width)] overflow-y-auto overscroll-contain rounded-md border border-border-strong bg-surface p-1 shadow-lg outline-none";
// react-aria sizes the popover to the space left on screen but never clips it; see ComboBox.
const POPOVER_MAX_HEIGHT = 288;

// Stable references: a pinned null selection keeps react-stately from writing a picked row's label
// back into the text, and the rows arrive already matched, so its own filter must keep them all.
const selectionValue = null;
const matchesEverything = () => true;
const noop = () => {};

/** With menuTrigger="manual" nothing opens the list on its own: this opens it while rows match typed text. */
function OpenWhileTyping({
  shouldOpen,
  text,
}: Readonly<{ shouldOpen: boolean; text: string }>) {
  const state = useContext(ComboBoxStateContext);
  const stateRef = useRef(state);
  const isFocused = state?.isFocused === true;
  useEffect(() => {
    stateRef.current = state;
  });
  useEffect(() => {
    const current = stateRef.current;
    if (current === null || !isFocused) return;
    if (shouldOpen) current.open();
    else current.close();
  }, [shouldOpen, isFocused, text]);
  return null;
}

/** The field's text lane as a combobox, so the rows under the chip box read as one control. */
export function TagInputSuggestions({
  label,
  text,
  rows,
  onTextChange,
  onPick,
  onKeyDown,
  onBlur,
  boxRef,
  inputRef,
  inputClassName,
  className,
  placeholder,
  describedBy,
  isInvalid,
}: Readonly<TagInputSuggestionsProps>) {
  const options = rows.map((row) => ({ id: row, label: row }));
  return (
    // The capture phase runs before the combobox swallows Enter to close its list.
    <div className={className} onKeyDownCapture={onKeyDown}>
      <AriaComboBox
        inputValue={text}
        onInputChange={onTextChange}
        onChange={(key) => {
          if (key !== null) onPick(String(key));
        }}
        value={selectionValue}
        items={options}
        allowsCustomValue
        menuTrigger="manual"
        defaultFilter={matchesEverything}
        onBlur={onBlur}
        isInvalid={isInvalid}
      >
        <OpenWhileTyping
          shouldOpen={rows.length > 0 && text.trim() !== ""}
          text={text}
        />
        <Label className="sr-only">{label}</Label>
        <Group>
          <Input
            ref={inputRef}
            aria-describedby={describedBy}
            {...(placeholder === undefined ? {} : { placeholder })}
            className={inputClassName}
          />
        </Group>
        {rows.length > 0 && (
          <Popover
            triggerRef={boxRef}
            maxHeight={POPOVER_MAX_HEIGHT}
            className={popoverClass}
          >
            <ComboBoxSuggestions
              options={options}
              statusMessage={undefined}
              hintStyle={undefined}
              hasMore={false}
              sentinelRef={noop}
            />
          </Popover>
        )}
      </AriaComboBox>
    </div>
  );
}
