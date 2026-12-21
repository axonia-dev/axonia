import { render } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { useInstallationVersion } from "@/selfhosted/features/installation-version/api/use-installation-version";
import { VersionPrefetch } from "@/selfhosted/features/installation-version/ui/VersionPrefetch";

vi.mock(
  "@/selfhosted/features/installation-version/api/use-installation-version",
  () => ({ useInstallationVersion: vi.fn() }),
);

describe("VersionPrefetch", () => {
  it("reads the version and renders nothing", () => {
    // when
    const { container } = render(<VersionPrefetch />);

    // then
    expect(vi.mocked(useInstallationVersion)).toHaveBeenCalled();
    expect(container).toBeEmptyDOMElement();
  });
});
