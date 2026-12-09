package dev.axonia.expertise.adapter.in.web;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.CoreWebMvcTest;
import dev.axonia.expertise.application.TagLookup;
import dev.axonia.expertise.application.TagLookupService;
import tools.jackson.core.JacksonException;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@CoreWebMvcTest(controllers = TagLookupController.class)
class TagLookupControllerTest extends ControllerTestSupport {

    @MockitoBean
    private TagLookupService tagLookupService;

    @Test
    void lookup_passesSlugAndQuery() throws JacksonException {

        // given
        when(tagLookupService.lookup("eng", "kaf")).thenReturn(new TagLookup(List.of("kafka"), false));

        // when
        var actual = mvc.get().uri("/axonia/communities/{slug}/tags", "eng").queryParam("q", "kaf").exchange();

        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson().extractingPath("$.matches[0]").isEqualTo("kafka");
        actual.assertThat().bodyJson().extractingPath("$.exists").isEqualTo(false);
        verify(tagLookupService).lookup("eng", "kaf");
    }

    @Test
    void lookup_defaultsQueryToEmpty() {

        // given
        when(tagLookupService.lookup("eng", "")).thenReturn(new TagLookup(List.of(), false));

        // when
        var actual = mvc.get().uri("/axonia/communities/{slug}/tags", "eng").exchange();

        // then
        actual.assertThat().hasStatus2xxSuccessful();
        verify(tagLookupService).lookup("eng", "");
    }
}
