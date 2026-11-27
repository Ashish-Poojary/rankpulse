package com.demo.ranktracker;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:rank-service-test;DB_CLOSE_DELAY=-1",
        "tracker.domain=baeldung.com",
        "tracker.check-on-startup=false",
        "tracker.check-cron=-",
        "search.api-key=test-key"
})
class RankServiceTest {

    @Autowired
    private RankService rankService;

    @Autowired
    private JdbcClient db;

    @MockitoBean
    private SearchApiClient searchApi;

    @BeforeEach
    void cleanDb() {
        db.sql("DELETE FROM ranking").update();
        db.sql("DELETE FROM competitor").update();
        db.sql("DELETE FROM tracked_keyword").update();
    }

    @Test
    void calculatesChangeAndAlertsAccurately() {
        assertThat(RankService.calculateChange(11, 8)).isEqualTo("▲ 3");
        assertThat(RankService.calculateChange(8, 12)).isEqualTo("▼ 4");
        assertThat(RankService.calculateChange(null, 5)).isEmpty();

        assertThat(RankService.calculateAlert(11, 8)).isEqualTo("entered the top 10 (#11 → #8)");
        assertThat(RankService.calculateAlert(38, null)).isEqualTo("dropped out of the top 100 (was #38)");
        assertThat(RankService.calculateAlert(9, 15)).isEqualTo("moved down 6 places (#9 → #15)");
        assertThat(RankService.calculateAlert(22, 20)).isNull();
    }

    @Test
    void tracksOwnerAndCompetitorsWithSingleApiCallAndPreventsSameDayDuplicate() {
        when(searchApi.top100(eq("java streams"), anyString(), anyString())).thenReturn(List.of(
                new SearchApiClient.Result(1, "https://docs.oracle.com/streams", "docs.oracle.com"),
                new SearchApiClient.Result(2, "https://spring.io/guides", "spring.io"),
                new SearchApiClient.Result(6, "https://www.baeldung.com/java-8-streams", "www.baeldung.com")
        ));

        rankService.trackKeyword("https://www.Baeldung.com/", "  Java   Streams ", "spring.io");
        // Second call on the same day must not invoke SearchApi again.
        rankService.trackKeyword("baeldung.com", "java streams", null);

        verify(searchApi, times(1)).top100(eq("java streams"), anyString(), anyString());

        RankService.DashboardData data = rankService.buildDashboard("baeldung.com");
        assertThat(data.rows()).hasSize(1);
        RankService.KeywordRow row = data.rows().getFirst();
        assertThat(row.keyword()).isEqualTo("java streams");
        assertThat(row.position()).isEqualTo(6);
        assertThat(row.competitorRanks()).hasSize(1);
        assertThat(row.competitorRanks().getFirst().domain()).isEqualTo("spring.io");
        assertThat(row.competitorRanks().getFirst().position()).isEqualTo(2);
    }

    @Test
    void deletesKeywordAndStopsTrackingIt() {
        when(searchApi.top100(eq("spring boot"), anyString(), anyString())).thenReturn(List.of(
                new SearchApiClient.Result(3, "https://www.baeldung.com/spring-boot", "www.baeldung.com")
        ));

        rankService.trackKeyword("baeldung.com", "spring boot", null);
        assertThat(rankService.buildDashboard("baeldung.com").rows()).hasSize(1);

        rankService.deleteKeyword("baeldung.com", "spring boot");
        assertThat(rankService.buildDashboard("baeldung.com").rows()).isEmpty();
    }

    @Test
    void checkAllDeduplicatesSharedKeywordsAcrossDomains() {
        when(searchApi.top100(eq("java streams"), anyString(), anyString())).thenReturn(List.of(
                new SearchApiClient.Result(2, "https://spring.io/guides", "spring.io"),
                new SearchApiClient.Result(6, "https://www.baeldung.com/java-8-streams", "www.baeldung.com")
        ));

        db.sql("INSERT INTO tracked_keyword (domain, keyword) VALUES ('baeldung.com', 'java streams'), ('spring.io', 'java streams')")
                .update();

        rankService.checkAll();

        verify(searchApi, times(1)).top100(eq("java streams"), anyString(), anyString());
        assertThat(rankService.buildDashboard("baeldung.com").rows().getFirst().position()).isEqualTo(6);
        assertThat(rankService.buildDashboard("spring.io").rows().getFirst().position()).isEqualTo(2);
    }

    @Test
    void doesNotSaveKeywordOrRankingWhenSearchApiFails() {
        when(searchApi.top100(eq("broken query"), anyString(), anyString()))
                .thenThrow(new SearchApiException("SearchApi unavailable"));

        assertThatThrownBy(() -> rankService.trackKeyword("baeldung.com", "broken query", "spring.io"))
                .isInstanceOf(SearchApiException.class)
                .hasMessageContaining("SearchApi unavailable");

        Integer trackedCount = db.sql("SELECT COUNT(*) FROM tracked_keyword").query(Integer.class).single();
        Integer rankingCount = db.sql("SELECT COUNT(*) FROM ranking").query(Integer.class).single();
        assertThat(trackedCount).isZero();
        assertThat(rankingCount).isZero();

        // Also ensure scheduled checkAll() does not insert a fake null ranking on API failure.
        db.sql("INSERT INTO tracked_keyword (domain, keyword) VALUES ('baeldung.com', 'broken query')").update();
        rankService.checkAll();

        Integer rankingCountAfterScheduled = db.sql("SELECT COUNT(*) FROM ranking").query(Integer.class).single();
        assertThat(rankingCountAfterScheduled).isZero();
    }

    @Test
    void migratesLegacySchemaWithoutLosingExistingRankings() {
        DriverManagerDataSource legacyDs = new DriverManagerDataSource(
                "jdbc:h2:mem:legacy-migration-test;DB_CLOSE_DELAY=-1", "sa", "");
        JdbcClient legacyDb = JdbcClient.create(legacyDs);

        legacyDb.sql("""
                CREATE TABLE tracked_keyword (
                    domain VARCHAR(255) NOT NULL,
                    keyword VARCHAR(255) NOT NULL,
                    PRIMARY KEY (domain, keyword)
                )
                """).update();
        legacyDb.sql("""
                CREATE TABLE ranking (
                    keyword VARCHAR(255) NOT NULL,
                    checked_on DATE NOT NULL,
                    position INT,
                    PRIMARY KEY (keyword, checked_on)
                )
                """).update();
        legacyDb.sql("INSERT INTO ranking (keyword, checked_on, position) VALUES ('java streams', CURRENT_DATE, 6)")
                .update();

        RankRepository legacyRepo = new RankRepository(legacyDb);
        legacyRepo.migrateLegacySchemaIfNeeded("baeldung.com");

        assertThat(legacyRepo.findKeywordsByDomain("baeldung.com")).containsExactly("java streams");
        assertThat(legacyRepo.findRankingsForDomains(List.of("baeldung.com"))).hasSize(1);
    }
}
