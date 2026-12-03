package dev.axonia.health.api.spi;

/**
 * Authorization seam for the Organization-wide {@code health:read}, which opens every community's health without
 * membership. Implemented by dev.axonia.access.adapter.out.health.HealthReadGateAdapter.
 */
public interface HealthReadGate {

    boolean holdsHealthRead();
}
