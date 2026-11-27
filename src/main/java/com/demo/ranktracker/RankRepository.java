package com.demo.ranktracker;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * Persistence layer for tracked keywords, competitors, and daily ranking snapshots.
 */
@Repository
public class RankRepository {

    private final JdbcClient db;

    public RankRepository(JdbcClient db) {
        this.db = db;
    }

    public void migrateLegacySchemaIfNeeded(String defaultDomain) {
        Integer hasDomainCol = db.sql("""
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.COLUMNS
                WHERE UPPER(TABLE_NAME) = 'RANKING'
                  AND UPPER(COLUMN_NAME) = 'DOMAIN'
                """)
                .query(Integer.class)
                .single();

        if (hasDomainCol != null && hasDomainCol == 0) {
            String normalizedDomain = DomainNormalizer.normalizeDomain(defaultDomain);
            String fallback = normalizedDomain.isEmpty() ? "example.com" : normalizedDomain;
            db.sql("ALTER TABLE ranking ADD COLUMN domain VARCHAR(255)").update();
            db.sql("UPDATE ranking SET domain = ? WHERE domain IS NULL").params(fallback).update();
            db.sql("ALTER TABLE ranking ALTER COLUMN domain SET NOT NULL").update();
            db.sql("ALTER TABLE ranking DROP PRIMARY KEY").update();
            db.sql("ALTER TABLE ranking ADD PRIMARY KEY (domain, keyword, checked_on)").update();
            db.sql("""
                    MERGE INTO tracked_keyword (domain, keyword)
                    KEY (domain, keyword)
                    SELECT DISTINCT LOWER(domain), LOWER(TRIM(keyword)) FROM ranking
                    """).update();
        }
    }

    public List<String> findAllDomains() {
        return db.sql("""
                SELECT DISTINCT domain FROM (
                    SELECT domain FROM tracked_keyword
                    UNION
                    SELECT owner_domain AS domain FROM competitor
                ) ORDER BY domain
                """)
                .query(String.class)
                .list();
    }

    public List<TrackedKeyword> findAllTrackedKeywords() {
        return db.sql("SELECT domain, keyword FROM tracked_keyword ORDER BY domain, keyword")
                .query(TrackedKeyword.class)
                .list();
    }

    public List<String> findKeywordsByDomain(String domain) {
        return db.sql("SELECT keyword FROM tracked_keyword WHERE domain = ? ORDER BY keyword")
                .params(domain)
                .query(String.class)
                .list();
    }

    public void saveTrackedKeyword(String domain, String keyword) {
        db.sql("MERGE INTO tracked_keyword (domain, keyword) KEY (domain, keyword) VALUES (?, ?)")
                .params(domain, keyword)
                .update();
    }

    public void deleteTrackedKeyword(String domain, String keyword) {
        db.sql("DELETE FROM tracked_keyword WHERE domain = ? AND keyword = ?")
                .params(domain, keyword)
                .update();
        db.sql("DELETE FROM ranking WHERE domain = ? AND keyword = ?")
                .params(domain, keyword)
                .update();
    }

    public List<String> findCompetitors(String ownerDomain) {
        return db.sql("SELECT competitor_domain FROM competitor WHERE owner_domain = ? ORDER BY competitor_domain")
                .params(ownerDomain)
                .query(String.class)
                .list();
    }

    public void saveCompetitor(String ownerDomain, String competitorDomain) {
        db.sql("MERGE INTO competitor (owner_domain, competitor_domain) KEY (owner_domain, competitor_domain) VALUES (?, ?)")
                .params(ownerDomain, competitorDomain)
                .update();
    }

    public void deleteCompetitor(String ownerDomain, String competitorDomain) {
        db.sql("DELETE FROM competitor WHERE owner_domain = ? AND competitor_domain = ?")
                .params(ownerDomain, competitorDomain)
                .update();
    }

    public boolean hasRankingOn(String domain, String keyword, LocalDate date) {
        Integer count = db.sql("SELECT COUNT(*) FROM ranking WHERE domain = ? AND keyword = ? AND checked_on = ?")
                .params(domain, keyword, date)
                .query(Integer.class)
                .single();
        return count != null && count > 0;
    }

    public void upsertRanking(String domain, String keyword, LocalDate date, Integer position) {
        db.sql("""
                MERGE INTO ranking (domain, keyword, checked_on, position)
                KEY (domain, keyword, checked_on)
                VALUES (?, ?, ?, ?)
                """)
                .params(domain, keyword, date, position)
                .update();
    }

    public List<Ranking> findRankingsForDomains(Collection<String> domains) {
        if (domains == null || domains.isEmpty()) {
            return List.of();
        }
        return db.sql("SELECT domain, keyword, checked_on, position FROM ranking WHERE domain IN (:domains) ORDER BY checked_on")
                .param("domains", domains)
                .query(Ranking.class)
                .list();
    }

    record TrackedKeyword(String domain, String keyword) {
    }

    record Ranking(String domain, String keyword, LocalDate checkedOn, Integer position) {
    }
}
