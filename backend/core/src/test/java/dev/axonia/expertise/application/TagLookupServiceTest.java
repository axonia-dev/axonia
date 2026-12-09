package dev.axonia.expertise.application;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import dev.axonia.expertise.application.port.out.CommunityAccess;
import dev.axonia.expertise.application.port.out.OrganizationContext;
import dev.axonia.expertise.application.port.out.TagAliasRepository;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings(strictness = Strictness.LENIENT)
class TagLookupServiceTest {

    @Mock
    private OrganizationContext organizationContext;
    @Mock
    private CommunityAccess communityAccess;
    @Mock
    private CurationScope curationScope;
    @Mock
    private TagAliasRepository tagAliasRepository;

    private TagLookupService sut;

    @BeforeEach
    void setUp() {

        sut = new TagLookupService(organizationContext, communityAccess, curationScope, tagAliasRepository);
        when(organizationContext.organizationId()).thenReturn("org-1");
        when(communityAccess.communityIdForSlug("eng")).thenReturn(1L);
        when(curationScope.visibleTagsOf("org-1", 1L)).thenReturn(List.of("apache-kafka", "kafka-streams"));
        when(tagAliasRepository.aliasMap("org-1", 1L)).thenReturn(Map.of("apache-kafka", "kafka"));
    }

    @Test
    void lookup_foldsVariantsOntoCanonical() {

        // when
        var actual = sut.lookup("eng", "kaf");

        // then
        assertThat(actual).isEqualTo(new TagLookup(List.of("kafka", "kafka-streams"), false));
    }

    @Test
    void lookup_existsForAVariant() {

        // when
        var actual = sut.lookup("eng", "apache-kafka");

        // then
        assertThat(actual.exists()).isTrue();
    }

    @Test
    void lookup_existsForACanonicalOnlyVariantsCarry() {

        // when
        var actual = sut.lookup("eng", "kafka");

        // then
        assertThat(actual.exists()).isTrue();
    }

    @Test
    void lookup_existsForAnUnnormalizedSpelling() {

        // given
        when(curationScope.visibleTagsOf("org-1", 1L)).thenReturn(List.of("spring-boot"));
        when(tagAliasRepository.aliasMap("org-1", 1L)).thenReturn(Map.of());

        // when
        var actual = sut.lookup("eng", "Spring Boot");

        // then
        assertThat(actual).isEqualTo(new TagLookup(List.of("spring-boot"), true));
    }

    @Test
    void lookup_blankQueryReadsNothing() {

        // when
        var spaces = sut.lookup("eng", "  ");
        var dashes = sut.lookup("eng", "--");

        // then
        assertThat(spaces).isEqualTo(new TagLookup(List.of(), false));
        assertThat(dashes).isEqualTo(new TagLookup(List.of(), false));
        verifyNoInteractions(curationScope);
    }

    @Test
    void lookup_blankQueryStillResolvesTheCommunity() {

        // given
        when(communityAccess.communityIdForSlug("nowhere")).thenThrow(new NotFoundException("Community not found"));

        // when
        var actual = catchThrowable(() -> sut.lookup("nowhere", "  "));

        // then
        assertThat(actual).isInstanceOf(NotFoundException.class);
    }
}
