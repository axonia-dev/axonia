import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { CaptureArtifactForm } from "@/features/knowledge/ui/CaptureArtifactForm";
import { inQueryClient } from "@/test/query-client";

vi.mock("@/features/knowledge/api/use-artifact-types", () => ({
  useArtifactTypes: () => ({
    data: [{ id: 3, label: "Recording", icon: null, accentColor: null }],
  }),
}));
vi.mock("@/features/knowledge/api/use-artifacts", () => ({
  useCaptureArtifact: vi.fn(),
}));
vi.mock("@/features/community/api/use-management-access", () => ({
  useManagementAccess: () => ({ credit: false, isLoading: false }),
}));
vi.mock("@/features/expertise/adapters/http-expertise-gateway", () => ({
  httpExpertiseGateway: { tagLookup: vi.fn() },
}));

import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";
import { useCaptureArtifact } from "@/features/knowledge/api/use-artifacts";

let user: ReturnType<typeof userEvent.setup>;
let mutate: ReturnType<typeof vi.fn>;

async function renderReadyForm() {
  render(
    <CaptureArtifactForm
      slug="backend-guild"
      defaultTitle="June dojo"
      defaultUrl="https://example.com/rec"
      provenance={{ sessionId: 9 }}
      onCaptured={vi.fn()}
    />,
    inQueryClient(),
  );
  await user.click(screen.getByRole("button", { name: /type/i }));
  await user.click(await screen.findByRole("option", { name: "Recording" }));
}

const save = () => screen.getByRole("button", { name: /^save$/i });

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  mutate = vi.fn();
  vi.mocked(useCaptureArtifact).mockReturnValue({
    mutate,
    isError: false,
  } as never);
  vi.mocked(httpExpertiseGateway.tagLookup).mockImplementation((_slug, q) =>
    Promise.resolve({ matches: [], exists: q !== "kafak" }),
  );
});

describe("CaptureArtifactForm - tags", () => {
  it("asks about a new tag still in the field instead of saving", async () => {
    // given
    await renderReadyForm();
    await user.type(screen.getByRole("combobox", { name: "Tags" }), "kafak");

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
    await renderReadyForm();
    await user.type(screen.getByRole("combobox", { name: "Tags" }), "kafka");

    // when
    await user.click(save());

    // then
    await waitFor(() => expect(mutate).toHaveBeenCalledOnce());
    expect(mutate.mock.calls[0]?.[0]).toMatchObject({ tags: ["kafka"] });
  });

  it("saves a new tag with one click on Save once it is added", async () => {
    // given
    await renderReadyForm();
    await user.type(screen.getByRole("combobox", { name: "Tags" }), "kafak");
    await user.click(save());

    // when
    await user.click(await screen.findByRole("button", { name: "Add kafak" }));

    // then
    await waitFor(() => expect(mutate).toHaveBeenCalledOnce());
    expect(mutate.mock.calls[0]?.[0]).toMatchObject({ tags: ["kafak"] });
  });

  it("saves nothing when the new tag is cancelled, and a later Save asks again", async () => {
    // given
    await renderReadyForm();
    await user.type(screen.getByRole("combobox", { name: "Tags" }), "kafak");
    await user.click(save());

    // when
    await user.click(await screen.findByRole("button", { name: "Cancel" }));

    // then
    await waitFor(() =>
      expect(screen.getByRole("combobox", { name: "Tags" })).toHaveFocus(),
    );
    expect(mutate).not.toHaveBeenCalled();
    await user.click(save());
    expect(
      await screen.findByRole("alertdialog", { name: "Add a new tag?" }),
    ).toBeInTheDocument();
    expect(mutate).not.toHaveBeenCalled();
  });

  it("saves with Enter in another field once the tag field settles", async () => {
    // given
    await renderReadyForm();
    await user.type(screen.getByRole("combobox", { name: "Tags" }), "kafka");

    // when
    await user.type(screen.getByRole("textbox", { name: /title/i }), "{Enter}");

    // then
    await waitFor(() => expect(mutate).toHaveBeenCalledOnce());
    expect(mutate.mock.calls[0]?.[0]).toMatchObject({ tags: ["kafka"] });
  });

  it("saves a new tag committed with Enter once it is added", async () => {
    // given
    await renderReadyForm();
    await user.type(
      screen.getByRole("combobox", { name: "Tags" }),
      "kafak{Enter}",
    );
    await user.click(await screen.findByRole("button", { name: "Add kafak" }));
    await waitFor(() => expect(save()).toBeEnabled());

    // when
    await user.click(save());

    // then
    expect(mutate).toHaveBeenCalledOnce();
    expect(mutate.mock.calls[0]?.[0]).toMatchObject({ tags: ["kafak"] });
  });

  it("adds a tag the community already has without asking", async () => {
    // given
    await renderReadyForm();

    // when
    await user.type(
      screen.getByRole("combobox", { name: "Tags" }),
      "kafka{Enter}",
    );

    // then
    expect(await screen.findByText("kafka")).toBeInTheDocument();
    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
    await waitFor(() => expect(save()).toBeEnabled());
  });

  it("submits the capture input with entered tags and provenance", async () => {
    // given
    await renderReadyForm();
    await user.type(
      screen.getByRole("combobox", { name: "Tags" }),
      "architecture{Enter}dojo{Enter}",
    );
    await screen.findByRole("button", { name: "Remove tag dojo" });
    await waitFor(() => expect(save()).toBeEnabled());

    // when
    await user.click(save());

    // then
    expect(mutate.mock.calls[0]?.[0]).toEqual({
      title: "June dojo",
      typeId: 3,
      url: "https://example.com/rec",
      description: "",
      tags: ["architecture", "dojo"],
      provenance: { sessionId: 9 },
    });
  });
});
