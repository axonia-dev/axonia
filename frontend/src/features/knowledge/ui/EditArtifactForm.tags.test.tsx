import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { Artifact } from "@/features/knowledge/domain/artifact";
import { EditArtifactForm } from "@/features/knowledge/ui/EditArtifactForm";
import { inQueryClient } from "@/test/query-client";

vi.mock("@/features/knowledge/api/use-artifact-types", () => ({
  useArtifactTypes: () => ({
    data: [{ id: 3, label: "Recording", icon: null, accentColor: null }],
  }),
}));
vi.mock("@/features/knowledge/api/use-artifacts", () => ({
  useEditArtifact: vi.fn(),
}));
vi.mock("@/features/expertise/adapters/http-expertise-gateway", () => ({
  httpExpertiseGateway: { tagLookup: vi.fn() },
}));

import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";
import { useEditArtifact } from "@/features/knowledge/api/use-artifacts";

const artifact = {
  id: 1,
  typeId: 3,
  title: "Hexagonal talk",
  description: "A great talk",
  url: "https://example.com/talk",
  tags: ["ddd"],
} as Artifact;

let user: ReturnType<typeof userEvent.setup>;
let mutate: ReturnType<typeof vi.fn>;

function renderForm() {
  render(
    <EditArtifactForm artifact={artifact} slug="eng" onDone={vi.fn()} />,
    inQueryClient(),
  );
  return screen.getByRole("combobox", { name: "Tags" });
}

const save = () => screen.getByRole("button", { name: "Save" });

function savedTags() {
  const [sent] = mutate.mock.calls[0] as [{ input: { tags: string[] } }];
  return sent.input.tags;
}

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  mutate = vi.fn();
  vi.mocked(useEditArtifact).mockReturnValue({
    mutate,
    isPending: false,
    error: null,
  } as never);
  vi.mocked(httpExpertiseGateway.tagLookup).mockImplementation((_slug, q) =>
    Promise.resolve({ matches: [], exists: q !== "kafak" }),
  );
});

describe("EditArtifactForm - tags", () => {
  it("holds the save while a new tag in the field is being asked about", async () => {
    // given
    await user.type(renderForm(), "kafak");

    // when
    await user.click(save());

    // then
    expect(
      await screen.findByRole("alertdialog", { name: "Add a new tag?" }),
    ).toBeInTheDocument();
    expect(mutate).not.toHaveBeenCalled();
  });

  it("saves a tag the community has with one click on Save", async () => {
    // given
    await user.type(renderForm(), "kafka");

    // when
    await user.click(save());

    // then
    await waitFor(() => expect(mutate).toHaveBeenCalledOnce());
    expect(savedTags()).toEqual(["ddd", "kafka"]);
  });

  it("saves a new tag with one click on Save once it is added", async () => {
    // given
    await user.type(renderForm(), "kafak");
    await user.click(save());

    // when
    await user.click(await screen.findByRole("button", { name: "Add kafak" }));

    // then
    await waitFor(() => expect(mutate).toHaveBeenCalledOnce());
    expect(savedTags()).toEqual(["ddd", "kafak"]);
  });

  it("saves nothing when the new tag is cancelled", async () => {
    // given
    const field = renderForm();
    await user.type(field, "kafak");
    await user.click(save());

    // when
    await user.click(await screen.findByRole("button", { name: "Cancel" }));

    // then
    await waitFor(() => expect(field).toHaveValue("kafak"));
    expect(mutate).not.toHaveBeenCalled();
  });
});
