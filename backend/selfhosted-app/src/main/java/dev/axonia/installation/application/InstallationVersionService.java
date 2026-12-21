package dev.axonia.installation.application;

import org.springframework.stereotype.Service;

import dev.axonia.installation.application.port.out.RunningReleaseSource;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class InstallationVersionService {

    private final RunningReleaseSource running;

    private final UpdateCheck updateCheck;

    public InstallationVersionView version() {

        return InstallationVersionView.of(running.current(), updateCheck.status());
    }
}
