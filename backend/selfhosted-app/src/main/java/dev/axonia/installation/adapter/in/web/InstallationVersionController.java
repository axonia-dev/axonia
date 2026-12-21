package dev.axonia.installation.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.installation.application.InstallationVersionService;
import dev.axonia.installation.application.InstallationVersionView;
import lombok.RequiredArgsConstructor;

/** Open to every member, as a bug report needs the version whoever files it. */
@RestController
@RequiredArgsConstructor
class InstallationVersionController {

    private final InstallationVersionService versions;

    @GetMapping("/${spring.application.name}/installation/version")
    InstallationVersionView version() {

        return versions.version();
    }
}
