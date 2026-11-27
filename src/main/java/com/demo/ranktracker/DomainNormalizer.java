package com.demo.ranktracker;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Normalizes and matches domain names and search keywords consistently.
 */
final class DomainNormalizer {

    private DomainNormalizer() {
    }

    static String normalizeDomain(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.strip().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) {
            return "";
        }
        if (value.startsWith("https://")) {
            value = value.substring("https://".length());
        } else if (value.startsWith("http://")) {
            value = value.substring("http://".length());
        }
        int slashIndex = value.indexOf('/');
        if (slashIndex >= 0) {
            value = value.substring(0, slashIndex);
        }
        int queryIndex = value.indexOf('?');
        if (queryIndex >= 0) {
            value = value.substring(0, queryIndex);
        }
        int portIndex = value.indexOf(':');
        if (portIndex >= 0) {
            value = value.substring(0, portIndex);
        }
        if (value.startsWith("www.")) {
            value = value.substring("www.".length());
        }
        return value.strip();
    }

    static String normalizeKeyword(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    static boolean matchesDomain(String resultDomain, String targetDomain) {
        String normalizedResult = normalizeDomain(resultDomain);
        String normalizedTarget = normalizeDomain(targetDomain);
        if (normalizedResult.isEmpty() || normalizedTarget.isEmpty()) {
            return false;
        }
        return normalizedResult.equals(normalizedTarget)
                || normalizedResult.endsWith("." + normalizedTarget);
    }

    static List<String> parseCompetitors(String rawCompetitors, String ownerDomain) {
        if (rawCompetitors == null || rawCompetitors.isBlank()) {
            return List.of();
        }
        String normalizedOwner = normalizeDomain(ownerDomain);
        List<String> competitors = new ArrayList<>();
        for (String part : rawCompetitors.split(",")) {
            String normalized = normalizeDomain(part);
            if (!normalized.isEmpty()
                    && !normalized.equals(normalizedOwner)
                    && !competitors.contains(normalized)) {
                competitors.add(normalized);
            }
        }
        return List.copyOf(competitors);
    }
}
