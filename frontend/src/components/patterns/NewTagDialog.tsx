import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { DialogFooter } from "@/components/ui/DialogFooter";

interface NewTagDialogProps {
  isOpen: boolean;
  /** Kept after closing, so the panel still reads right while it fades out. */
  candidate: string;
  onCancel: () => void;
  onAdd: () => void;
}

export function NewTagDialog({
  isOpen,
  candidate,
  onCancel,
  onAdd,
}: Readonly<NewTagDialogProps>) {
  return (
    <Dialog
      isOpen={isOpen}
      onOpenChange={(open) => {
        if (!open) onCancel();
      }}
      title="Add a new tag?"
      role="alertdialog"
    >
      <div className="flex flex-col gap-4">
        <p className="text-muted-foreground text-sm">
          {`“${candidate}” is not a tag in this community yet.`}
        </p>
        <DialogFooter>
          {/* oxlint-disable-next-line jsx-a11y/no-autofocus */}
          <Button variant="secondary" autoFocus onPress={onCancel}>
            Cancel
          </Button>
          <Button variant="primary" onPress={onAdd}>
            {`Add ${candidate}`}
          </Button>
        </DialogFooter>
      </div>
    </Dialog>
  );
}
