import { TriangleAlert } from "lucide-react";

import { Button } from "@/components/ui/Button";
import { warningNoticeClass } from "@/components/ui/notice";
import type { Mismatch } from "@/selfhosted/features/installation-version/domain/mismatch";

type Differing = Exclude<Mismatch, { kind: "none" }>;

function sentenceOf(mismatch: Differing): string {
  switch (mismatch.kind) {
    case "staleTab":
      return `This tab runs ${mismatch.tab}.`;
    case "parts":
      return `Edge runs ${mismatch.edge}, server runs ${mismatch.server}.`;
    case "tabAndServer":
      return `This tab runs ${mismatch.tab}, server runs ${mismatch.server}.`;
  }
}

/** Nothing when the parts agree: the dialog only ever warns, it never reassures. */
export function MismatchLine({ mismatch }: Readonly<{ mismatch: Mismatch }>) {
  if (mismatch.kind === "none") {
    return null;
  }
  return (
    <div className={warningNoticeClass}>
      <TriangleAlert aria-hidden className="size-4 shrink-0" />
      <p className="min-w-0 flex-1">{sentenceOf(mismatch)}</p>
      {mismatch.kind === "staleTab" && (
        <Button
          variant="outline"
          size="sm"
          onPress={() => globalThis.location.reload()}
        >
          Reload
        </Button>
      )}
    </div>
  );
}
