package com.demo.ranktracker;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Coordinates rank checks, deduplication across domains/competitors, alerts, and dashboard aggregation.
 */
@Service
public class RankService {

    private static final Logger log = LoggerFactory.getLogger(RankService.class);

    private final SearchApiClient searchApi;
    private final RankRepository repository;
    private final String defaultDomain;
    private final String defaultCountry;
    private final String defaultDevice;
    private final boolean checkOnStartup;

    public RankService(
            SearchApiClient searchApi,
            RankRepository repository,
            @Value("${tracker.domain:example.com}") String defaultDomain,
            @Value("${tracker.country:}") String defaultCountry,
            @Value("${tracker.device:desktop}") String defaultDevice,
            @Value("${tracker.check-on-startup:true}") boolean checkOnStartup) {
        this.searchApi = searchApi;
        this.repository = repository;
        String normalized = DomainNormalizer.normalizeDomain(defaultDomain);
        this.defaultDomain = normalized.isEmpty() ? "example.com" : normalized;
        this.defaultCountry = defaultCountry == null ? "" : defaultCountry.strip();
        this.defaultDevice = defaultDevice == null ? "" : defaultDevice.strip();
        this.checkOnStartup = checkOnStartup;
    }

    @PostConstruct
    void initSchema() {
        repository.migrateLegacySchemaIfNeeded(defaultDomain);
    }

    public String getDefaultDomain() {
        return defaultDomain;
    }

    public String trackKeyword(String rawDomain, String rawKeyword, String rawCompetitors) {
        String domain = DomainNormalizer.normalizeDomain(rawDomain);
        if (domain.isEmpty()) {
            domain = defaultDomain;
        }

        String keyword = DomainNormalizer.normalizeKeyword(rawKeyword);
        if (keyword.isEmpty()) {
            throw new IllegalArgumentException("Please enter a keyword to track.");
        }

        List<String> newCompetitors = DomainNormalizer.parseCompetitors(rawCompetitors, domain);
        Set<String> allCompetitors = new LinkedHashSet<>(repository.findCompetitors(domain));
        allCompetitors.addAll(newCompetitors);

        LocalDate today = LocalDate.now();
        List<String> targetsNeedingCheck = new ArrayList<>();
        if (!repository.hasRankingOn(domain, keyword, today)) {
            targetsNeedingCheck.add(domain);
        }
        for (String competitor : allCompetitors) {
            if (!repository.hasRankingOn(competitor, keyword, today)) {
                targetsNeedingCheck.add(competitor);
            }
        }

        List<SearchApiClient.Result> results = List.of();
        if (!targetsNeedingCheck.isEmpty()) {
            results = searchApi.top100(keyword, defaultCountry, defaultDevice);
        }

        repository.saveTrackedKeyword(domain, keyword);
        for (String competitor : newCompetitors) {
            repository.saveCompetitor(domain, competitor);
        }

        for (String target : targetsNeedingCheck) {
            Integer position = extractPosition(results, target);
            repository.upsertRanking(target, keyword, today, position);
            log.info("Position for keyword '{}' on domain '{}': {}", keyword, target,
                    position == null ? "Not in top 100" : "#" + position);
        }

        return domain;
    }

    public String deleteKeyword(String rawDomain, String rawKeyword) {
        String domain = DomainNormalizer.normalizeDomain(rawDomain);
        if (domain.isEmpty()) {
            domain = defaultDomain;
        }
        String keyword = DomainNormalizer.normalizeKeyword(rawKeyword);
        if (!keyword.isEmpty()) {
            repository.deleteTrackedKeyword(domain, keyword);
        }
        return domain;
    }

    public String addCompetitor(String rawOwnerDomain, String rawCompetitorDomain) {
        String owner = DomainNormalizer.normalizeDomain(rawOwnerDomain);
        if (owner.isEmpty()) {
            owner = defaultDomain;
        }
        String competitor = DomainNormalizer.normalizeDomain(rawCompetitorDomain);
        if (competitor.isEmpty()) {
            throw new IllegalArgumentException("Please enter a competitor domain (e.g. spring.io).");
        }
        if (competitor.equals(owner)) {
            throw new IllegalArgumentException("Competitor domain cannot be the same as the tracked domain.");
        }
        repository.saveCompetitor(owner, competitor);
        return owner;
    }

    public String deleteCompetitor(String rawOwnerDomain, String rawCompetitorDomain) {
        String owner = DomainNormalizer.normalizeDomain(rawOwnerDomain);
        if (owner.isEmpty()) {
            owner = defaultDomain;
        }
        String competitor = DomainNormalizer.normalizeDomain(rawCompetitorDomain);
        if (!competitor.isEmpty()) {
            repository.deleteCompetitor(owner, competitor);
        }
        return owner;
    }

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void checkAllOnStartup() {
        if (!checkOnStartup) {
            return;
        }
        checkAll();
    }

    @Scheduled(cron = "${tracker.check-cron:-}")
    public void checkAll() {
        List<RankRepository.TrackedKeyword> tracked = repository.findAllTrackedKeywords();
        if (tracked.isEmpty()) {
            return;
        }

        LocalDate today = LocalDate.now();
        Map<String, List<String>> competitorsCache = new LinkedHashMap<>();
        Map<String, Set<String>> uncheckedTargetsByKeyword = new LinkedHashMap<>();

        for (RankRepository.TrackedKeyword entry : tracked) {
            List<String> competitors = competitorsCache.computeIfAbsent(entry.domain(), repository::findCompetitors);
            List<String> candidates = new ArrayList<>();
            candidates.add(entry.domain());
            candidates.addAll(competitors);

            for (String target : candidates) {
                if (!repository.hasRankingOn(target, entry.keyword(), today)) {
                    uncheckedTargetsByKeyword
                            .computeIfAbsent(entry.keyword(), ignored -> new LinkedHashSet<>())
                            .add(target);
                }
            }
        }

        // Query SearchApi at most once per unique keyword across all domains and competitors.
        for (Map.Entry<String, Set<String>> entry : uncheckedTargetsByKeyword.entrySet()) {
            String keyword = entry.getKey();
            Set<String> targets = entry.getValue();
            try {
                List<SearchApiClient.Result> results = searchApi.top100(keyword, defaultCountry, defaultDevice);
                for (String target : targets) {
                    Integer position = extractPosition(results, target);
                    repository.upsertRanking(target, keyword, today, position);
                    log.info("Position for keyword '{}' on domain '{}': {}", keyword, target,
                            position == null ? "Not in top 100" : "#" + position);
                }
            } catch (Exception ex) {
                log.error("Error checking keyword '{}': {}", keyword, ex.getMessage());
            }
        }
    }

    public DashboardData buildDashboard(String requestedDomain) {
        Set<String> domainTabs = new TreeSet<>(repository.findAllDomains());
        String normalizedRequested = DomainNormalizer.normalizeDomain(requestedDomain);

        String activeDomain;
        if (!normalizedRequested.isEmpty()) {
            activeDomain = normalizedRequested;
        } else if (domainTabs.contains(defaultDomain) || domainTabs.isEmpty()) {
            activeDomain = defaultDomain;
        } else {
            activeDomain = domainTabs.iterator().next();
        }
        domainTabs.add(activeDomain);

        List<String> trackedKeywords = repository.findKeywordsByDomain(activeDomain);
        List<String> competitors = repository.findCompetitors(activeDomain);

        Set<String> domainsToLoad = new LinkedHashSet<>();
        domainsToLoad.add(activeDomain);
        domainsToLoad.addAll(competitors);

        List<RankRepository.Ranking> allRankings = repository.findRankingsForDomains(domainsToLoad);
        Set<String> trackedSet = Set.copyOf(trackedKeywords);

        // Organize rankings as domain -> keyword -> chronological list
        Map<String, Map<String, List<RankRepository.Ranking>>> byDomainAndKeyword = new LinkedHashMap<>();
        for (RankRepository.Ranking r : allRankings) {
            if (!trackedSet.contains(r.keyword())) {
                continue;
            }
            byDomainAndKeyword
                    .computeIfAbsent(r.domain(), ignored -> new TreeMap<>())
                    .computeIfAbsent(r.keyword(), ignored -> new ArrayList<>())
                    .add(r);
        }

        Map<String, List<RankRepository.Ranking>> ownerHistoryByKeyword =
                byDomainAndKeyword.getOrDefault(activeDomain, Map.of());

        List<LocalDate> days = ownerHistoryByKeyword.values().stream()
                .flatMap(List::stream)
                .map(RankRepository.Ranking::checkedOn)
                .distinct()
                .sorted()
                .toList();

        List<KeywordRow> rows = new ArrayList<>();
        for (String keyword : trackedKeywords) {
            List<RankRepository.Ranking> history = ownerHistoryByKeyword.getOrDefault(keyword, List.of());
            Integer now = history.isEmpty() ? null : history.getLast().position();
            Integer before = history.size() > 1 ? history.get(history.size() - 2).position() : null;

            List<CompetitorRank> competitorRanks = new ArrayList<>();
            for (String comp : competitors) {
                List<RankRepository.Ranking> compHistory = byDomainAndKeyword
                        .getOrDefault(comp, Map.of())
                        .getOrDefault(keyword, List.of());
                if (!compHistory.isEmpty()) {
                    Integer compNow = compHistory.getLast().position();
                    Integer compBefore = compHistory.size() > 1
                            ? compHistory.get(compHistory.size() - 2).position()
                            : null;
                    competitorRanks.add(new CompetitorRank(comp, compNow, calculateChange(compBefore, compNow)));
                } else {
                    competitorRanks.add(new CompetitorRank(comp, null, ""));
                }
            }

            rows.add(new KeywordRow(
                    keyword,
                    now,
                    calculateChange(before, now),
                    calculateAlert(before, now),
                    competitorRanks));
        }

        Map<String, List<Integer>> lines = new TreeMap<>();
        for (String keyword : trackedKeywords) {
            List<RankRepository.Ranking> history = ownerHistoryByKeyword.getOrDefault(keyword, List.of());
            // HashMap.put allows null positions (100+ outside top 100), unlike Collectors.toMap.
            Map<LocalDate, Integer> byDay = new HashMap<>();
            for (RankRepository.Ranking ranking : history) {
                byDay.put(ranking.checkedOn(), ranking.position());
            }
            lines.put(keyword, days.stream().map(byDay::get).toList());
        }

        return new DashboardData(
                activeDomain,
                List.copyOf(domainTabs),
                rows,
                competitors,
                days,
                lines,
                defaultCountry,
                defaultDevice);
    }

    static Integer extractPosition(List<SearchApiClient.Result> results, String targetDomain) {
        if (results == null || results.isEmpty()) {
            return null;
        }
        return results.stream()
                .filter(result -> result.domain() != null && DomainNormalizer.matchesDomain(result.domain(), targetDomain))
                .map(SearchApiClient.Result::position)
                .findFirst()
                .orElse(null);
    }

    static String calculateChange(Integer before, Integer now) {
        if (before == null || now == null || before.equals(now)) {
            return "";
        }
        return now < before ? "▲ " + (before - now) : "▼ " + (now - before);
    }

    static String calculateAlert(Integer before, Integer now) {
        if (before == null || Objects.equals(before, now)) {
            return null;
        }
        if (now == null) {
            return "dropped out of the top 100 (was #" + before + ")";
        }
        if (before > 10 && now <= 10) {
            return "entered the top 10 (#" + before + " → #" + now + ")";
        }
        if (Math.abs(before - now) >= 5) {
            return "moved " + (now < before ? "up " : "down ") + Math.abs(before - now)
                    + " places (#" + before + " → #" + now + ")";
        }
        return null;
    }

    record CompetitorRank(String domain, Integer position, String change) {
    }

    record KeywordRow(
            String keyword,
            Integer position,
            String change,
            String alert,
            List<CompetitorRank> competitorRanks) {
    }

    record DashboardData(
            String activeDomain,
            List<String> allDomains,
            List<KeywordRow> rows,
            List<String> competitors,
            List<LocalDate> days,
            Map<String, List<Integer>> lines,
            String country,
            String device) {
    }
}
