package dev.axonia.access.adapter.out.health;

import org.springframework.stereotype.Component;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.access.api.Permission;
import dev.axonia.health.api.spi.HealthReadGate;
import lombok.RequiredArgsConstructor;

/** Satisfies the {@link HealthReadGate} port by delegating to {@link AuthorizationGate}. */
@Component
@RequiredArgsConstructor
class HealthReadGateAdapter implements HealthReadGate {

    private final AuthorizationGate gate;

    @Override
    public boolean holdsHealthRead() {
        return gate.hasPermission(Permission.HEALTH_READ);
    }
}
