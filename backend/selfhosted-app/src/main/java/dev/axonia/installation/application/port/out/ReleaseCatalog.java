package dev.axonia.installation.application.port.out;

import java.util.List;

import dev.axonia.installation.domain.PublishedRelease;

/** The releases of axonia published so far, drafts and pre-releases left out. */
public interface ReleaseCatalog {

    List<PublishedRelease> published() throws ReleaseCatalogException;
}
