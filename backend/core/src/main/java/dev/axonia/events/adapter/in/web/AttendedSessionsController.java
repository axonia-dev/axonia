package dev.axonia.events.adapter.in.web;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.events.application.AttendedSessionView;
import dev.axonia.events.application.AudienceService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/${spring.application.name}/sessions/attended")
@RequiredArgsConstructor
public class AttendedSessionsController {

    private final AudienceService audienceService;

    @GetMapping("/me")
    Page<AttendedSessionView> mine(@RequestParam(required = false) String community,
            @PageableDefault(size = 20) Pageable pageable) {

        return audienceService.attendedByMe(community, pageable);
    }
}
