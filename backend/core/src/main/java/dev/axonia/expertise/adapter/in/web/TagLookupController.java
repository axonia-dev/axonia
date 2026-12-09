package dev.axonia.expertise.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.expertise.application.TagLookup;
import dev.axonia.expertise.application.TagLookupService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/${spring.application.name}")
@RequiredArgsConstructor
class TagLookupController {

    private final TagLookupService tagLookupService;

    @GetMapping("/communities/{slug}/tags")
    TagLookup lookup(@PathVariable String slug, @RequestParam(defaultValue = "") String q) {

        return tagLookupService.lookup(slug, q);
    }
}
