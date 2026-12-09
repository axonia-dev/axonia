import { Lock, Plus } from "lucide-react";

import { Button } from "@/components/ui/Button";
import { cn } from "@/lib/cn";

const chipClass =
  "inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-xs font-medium";

interface TagInputChipsProps {
  lockedTags: readonly string[];
  value: readonly string[];
  /** Suggested tags the value does not name yet, drawn as add chips. */
  missing: readonly string[];
  onRemove: (tag: string) => void;
  onAdd: (tag: string) => void;
}

/** The chips ahead of the text lane: locked entries, the value, then the add chips. */
export function TagInputChips({
  lockedTags,
  value,
  missing,
  onRemove,
  onAdd,
}: Readonly<TagInputChipsProps>) {
  return (
    <>
      {lockedTags.map((tag) => (
        <span
          key={tag}
          className={cn(
            chipClass,
            "bg-surface-sunken text-muted-foreground border-border",
          )}
        >
          <Lock size={11} aria-hidden />
          {tag}
        </span>
      ))}
      {value.map((tag) => (
        <span
          key={tag}
          className={cn(
            chipClass,
            "bg-surface-sunken text-foreground border-border",
          )}
        >
          {tag}
          <Button
            variant="ghost"
            size="sm"
            aria-label={`Remove tag ${tag}`}
            onPress={() => onRemove(tag)}
            className="text-muted-foreground hover:text-foreground ml-0.5 h-4 w-4 rounded-full p-0"
          >
            ×
          </Button>
        </span>
      ))}
      {missing.map((tag) => (
        <Button
          key={tag}
          variant="ghost"
          size="sm"
          aria-label={`Add ${tag}`}
          onPress={() => onAdd(tag)}
          className={cn(
            chipClass,
            "border-border text-muted-foreground hover:border-border-strong hover:text-foreground border-dashed bg-transparent",
          )}
        >
          <Plus size={11} aria-hidden />
          {tag}
        </Button>
      ))}
    </>
  );
}
