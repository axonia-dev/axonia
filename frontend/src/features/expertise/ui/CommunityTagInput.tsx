import { useState } from "react";

import { TagInput, type TagInputProps } from "@/components/ui/TagInput";
import { useNewTagConfirmation } from "@/features/expertise/api/use-new-tag-confirmation";
import { useTagLookup } from "@/features/expertise/api/use-tag-lookup";

type CommunityTagInputProps = Omit<
  TagInputProps,
  "suggestions" | "onQueryChange" | "confirmAdd"
> & { slug: string };

/** A tag field that offers the community's tags while typing and asks before adding a new one. */
export function CommunityTagInput({
  slug,
  ...props
}: Readonly<CommunityTagInputProps>) {
  const [query, setQuery] = useState("");
  const { matches } = useTagLookup(slug, query);
  const { confirmAdd, dialog } = useNewTagConfirmation(slug);
  return (
    <>
      <TagInput
        {...props}
        suggestions={matches}
        onQueryChange={setQuery}
        confirmAdd={confirmAdd}
      />
      {dialog}
    </>
  );
}
