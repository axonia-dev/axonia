package dev.axonia.installation.application;

/** Whether the installation may ask GitHub for newer releases at all. */
public interface UpdateCheckSettings {

    boolean enabled();
}
