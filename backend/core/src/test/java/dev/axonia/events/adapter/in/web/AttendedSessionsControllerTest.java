package dev.axonia.events.adapter.in.web;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.CoreWebMvcTest;
import dev.axonia.events.application.AttendedSessionView;
import dev.axonia.events.application.AudienceService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@CoreWebMvcTest(controllers = AttendedSessionsController.class)
class AttendedSessionsControllerTest extends ControllerTestSupport {

    @MockitoBean
    private AudienceService audienceService;

    @Test
    void mine_filtersByCommunity() {

        // given
        var pageable = PageRequest.of(1, 5);
        var view = new AttendedSessionView(8L, "backend-guild", "Backend Guild", "Kafka night",
                Instant.parse("2026-05-01T17:00:00Z"));
        when(audienceService.attendedByMe("backend-guild", pageable))
                .thenReturn(new PageImpl<>(List.of(view), pageable, 6));

        // when
        var actual = mvc.get().uri("/axonia/sessions/attended/me?community=backend-guild&page=1&size=5");

        // then
        actual.assertThat().hasStatus(200).bodyJson().extractingPath("$.content[0].communityName")
                .isEqualTo("Backend Guild");
    }

    @Test
    void mine_withoutCommunityReadsEverywhere() {

        // given
        when(audienceService.attendedByMe(isNull(), any())).thenReturn(new PageImpl<>(List.of()));

        // when
        var actual = mvc.get().uri("/axonia/sessions/attended/me");

        // then
        actual.assertThat().hasStatus(200).bodyJson().extractingPath("$.content").asArray().isEmpty();
    }
}
