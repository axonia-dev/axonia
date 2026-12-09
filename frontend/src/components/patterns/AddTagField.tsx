import { type KeyboardEvent, type ReactNode, useState } from "react";

import { Button } from "@/components/ui/Button";
import { ComboBox, type ComboBoxOption } from "@/components/ui/ComboBox";
import { isEnterOnTypedText } from "@/components/ui/combobox-enter";

interface Props {
  label: string;
  placeholder: string;
  options: ReadonlyArray<ComboBoxOption>;
  isPending: boolean;
  errorMessage?: string | undefined;
  /** Called with the typed text or a picked option's id; `done` clears the text once the tag is stored. */
  onAdd: (tag: string, done: () => void) => void;
  onTextChange?: () => void;
  /** Asked before typed text is added, never before a picked option; false keeps the text. */
  confirmAdd?: (tag: string) => Promise<boolean>;
  /** Leads the row, e.g. the community to add in. */
  picker?: ReactNode;
}

/** A free-text tag field with suggestions: owns only the text, and leaves storing the tag to its owner. */
export function AddTagField({
  label,
  placeholder,
  options,
  isPending,
  errorMessage,
  onAdd,
  onTextChange,
  confirmAdd,
  picker,
}: Readonly<Props>) {
  const [text, setText] = useState("");
  const [confirming, setConfirming] = useState(false);
  const busy = isPending || confirming;

  function add(tag: string) {
    if (busy || tag.trim() === "") return;
    onAdd(tag, () => setText(""));
  }

  function addTyped(tag: string) {
    if (confirmAdd === undefined || busy || tag.trim() === "") {
      add(tag);
      return;
    }
    setConfirming(true);
    void confirmAdd(tag)
      // A gate that fails must never strand the tag: it is added as if confirmed.
      .catch(() => true)
      .then((confirmed) => {
        setConfirming(false);
        // Text typed while the tag was being asked about is not the tag, so it stays.
        if (confirmed)
          onAdd(tag, () => setText((now) => (now === tag ? "" : now)));
      });
  }

  function changeText(next: string) {
    setText(next);
    onTextChange?.();
  }

  // The combobox swallows Enter while suggestions are open and only closes the list, so the
  // typed text is added here, before it gets there.
  function addOnEnter(event: KeyboardEvent) {
    if (isEnterOnTypedText(event)) addTyped(text);
  }

  const field = (
    <div className="flex min-w-0 flex-1 items-start gap-2">
      <div className="min-w-0 flex-1" onKeyDownCapture={addOnEnter}>
        <ComboBox
          label={label}
          hideLabel
          value={text}
          options={options}
          onInputChange={changeText}
          onSelect={(option) => add(option.id)}
          placeholder={placeholder}
          {...(errorMessage === undefined ? {} : { errorMessage })}
        />
      </div>
      <Button
        variant="secondary"
        isPending={busy}
        onPress={() => addTyped(text)}
      >
        Add
      </Button>
    </div>
  );

  if (picker === undefined) return field;

  // The row may sit in half a page, so it reads its own width rather than the viewport's.
  return (
    <div className="@container">
      <div className="flex flex-col gap-2 @lg:flex-row @lg:items-start">
        <div className="@lg:w-48 @lg:shrink-0">{picker}</div>
        {field}
      </div>
    </div>
  );
}
