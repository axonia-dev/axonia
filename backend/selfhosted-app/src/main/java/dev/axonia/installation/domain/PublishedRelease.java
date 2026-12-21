package dev.axonia.installation.domain;

import java.net.URI;
import java.time.Instant;

/** A release published on GitHub, with the page that tells what it changed. */
public record PublishedRelease(ReleaseVersion version, Instant publishedAt, URI url) {
}
