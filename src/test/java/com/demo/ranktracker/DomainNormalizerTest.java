package com.demo.ranktracker;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DomainNormalizerTest {

    @Test
    void normalizesUrlsAndSubdomains() {
        assertThat(DomainNormalizer.normalizeDomain("https://www.Baeldung.com/spring-boot?ref=1"))
                .isEqualTo("baeldung.com");
        assertThat(DomainNormalizer.normalizeDomain("http://spring.io:8080/guides"))
                .isEqualTo("spring.io");
        assertThat(DomainNormalizer.normalizeDomain("  DOCS.Spring.io  "))
                .isEqualTo("docs.spring.io");
        assertThat(DomainNormalizer.normalizeDomain("   ")).isEmpty();
    }

    @Test
    void normalizesKeywords() {
        assertThat(DomainNormalizer.normalizeKeyword("  Spring   Boot   Tutorial "))
                .isEqualTo("spring boot tutorial");
        assertThat(DomainNormalizer.normalizeKeyword(null)).isEmpty();
    }

    @Test
    void matchesExactAndSubdomainsOnly() {
        assertThat(DomainNormalizer.matchesDomain("www.baeldung.com", "baeldung.com")).isTrue();
        assertThat(DomainNormalizer.matchesDomain("docs.spring.io", "spring.io")).isTrue();
        assertThat(DomainNormalizer.matchesDomain("notbaeldung.com", "baeldung.com")).isFalse();
        assertThat(DomainNormalizer.matchesDomain(null, "baeldung.com")).isFalse();
    }

    @Test
    void parsesDeduplicatedCompetitorsExcludingOwner() {
        List<String> competitors = DomainNormalizer.parseCompetitors(
                "https://www.baeldung.com, spring.io, SPRING.IO, , geeksforgeeks.org",
                "baeldung.com");
        assertThat(competitors).containsExactly("spring.io", "geeksforgeeks.org");
    }
}
