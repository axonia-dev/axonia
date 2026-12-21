package dev.axonia.installation.application.port.out;

import dev.axonia.installation.domain.RunningRelease;

/** What this process runs, as its build recorded it. */
public interface RunningReleaseSource {

    RunningRelease current();
}
