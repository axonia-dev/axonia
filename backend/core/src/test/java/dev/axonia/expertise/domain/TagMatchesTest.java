package dev.axonia.expertise.domain;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TagMatchesTest {

    @Test
    void prefixMatchesComeBeforeContainingOnes() {

        // given
        var names = List.of("confluent-kafka", "kafka-streams", "kafka", "java");

        // when
        var actual = TagMatches.matching(names, "kaf", 20);

        // then
        assertThat(actual).containsExactly("kafka", "kafka-streams", "confluent-kafka");
    }

    @Test
    void capsAtTheLimit() {

        // given
        var names = IntStream.range(0, 25).mapToObj(i -> "tag-%02d".formatted(i)).toList();

        // when
        var actual = TagMatches.matching(names, "tag", 20);

        // then
        assertThat(actual).hasSize(20).first().isEqualTo("tag-00");
    }

    @Test
    void nothingMatches() {

        // given
        var names = List.of("kafka", "java");

        // when
        var actual = TagMatches.matching(names, "rust", 20);

        // then
        assertThat(actual).isEmpty();
    }
}
