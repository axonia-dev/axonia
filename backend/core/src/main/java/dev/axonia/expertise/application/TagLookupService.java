package dev.axonia.expertise.application;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.community.api.TagNormalizer;
import dev.axonia.expertise.application.port.out.CommunityAccess;
import dev.axonia.expertise.application.port.out.OrganizationContext;
import dev.axonia.expertise.application.port.out.TagAliasRepository;
import dev.axonia.expertise.domain.AliasResolver;
import dev.axonia.expertise.domain.TagMatches;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TagLookupService {

    static final int MATCH_LIMIT = 20;

    private static final TagLookup NOTHING = new TagLookup(List.of(), false);

    private final OrganizationContext organizationContext;
    private final CommunityAccess communityAccess;
    private final CurationScope curationScope;
    private final TagAliasRepository tagAliasRepository;

    @Transactional(readOnly = true)
    public TagLookup lookup(String slug, String q) {

        var communityId = communityAccess.communityIdForSlug(slug);
        var query = TagNormalizer.normalize(q);
        if (query.isBlank()) {
            return NOTHING;
        }
        var org = organizationContext.organizationId();
        var names = curationScope.visibleTagsOf(org, communityId);
        var aliases = tagAliasRepository.aliasMap(org, communityId);
        var canonicals = names.stream().map(name -> AliasResolver.canonicalOf(name, aliases)).distinct().toList();
        var exists = names.contains(query) || canonicals.contains(query);
        return new TagLookup(TagMatches.matching(canonicals, query, MATCH_LIMIT), exists);
    }
}
