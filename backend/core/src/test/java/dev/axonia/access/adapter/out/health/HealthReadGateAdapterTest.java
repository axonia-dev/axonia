package dev.axonia.access.adapter.out.health;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.access.api.Permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class HealthReadGateAdapterTest {

    @Mock
    private AuthorizationGate gate;

    @InjectMocks
    private HealthReadGateAdapter sut;

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void answersWhetherTheCallerHoldsHealthRead(boolean held) {

        // given
        when(gate.hasPermission(Permission.HEALTH_READ)).thenReturn(held);

        // when
        var actual = sut.holdsHealthRead();

        // then
        assertThat(actual).isEqualTo(held);
    }
}
