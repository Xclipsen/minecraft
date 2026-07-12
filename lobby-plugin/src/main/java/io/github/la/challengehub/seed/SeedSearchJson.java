package io.github.la.challengehub.seed;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class SeedSearchJson {
    private SeedSearchJson() {
    }

    static ParsedSeedSearch parseToolResult(String json) {
        Map<String, Object> root = object(SimpleJson.parse(json));
        boolean timeout = bool(root.get("timeout"), false);
        String message = string(root.get("message"), "");
        if (timeout) {
            return new ParsedSeedSearch(null, List.of(), true, message);
        }

        SeedSearchResult best = result(root);
        List<SeedSearchResult> candidates = new ArrayList<>();
        Object rawCandidates = root.get("candidates");
        if (rawCandidates instanceof List<?> list) {
            for (Object rawCandidate : list) {
                candidates.add(result(object(rawCandidate)));
            }
        }
        if (candidates.isEmpty()) {
            candidates.add(best);
        }
        return new ParsedSeedSearch(best, List.copyOf(candidates), false, message);
    }

    static SeedFeatureMatch parseLavaValidationResult(String json) {
        Map<String, Object> root = object(SimpleJson.parse(json));
        if (!bool(root.get("success"), false)) {
            return null;
        }
        return new SeedFeatureMatch(
            "lava_pool",
            "overworld",
            integer(root.get("x"), 0),
            integer(root.get("y"), 0),
            integer(root.get("z"), 0),
            number(root.get("distance"), 0.0D),
            true
        );
    }

    private static SeedSearchResult result(Map<String, Object> root) {
        List<SeedFeatureMatch> matches = new ArrayList<>();
        Object rawMatches = root.get("matches");
        if (rawMatches instanceof List<?> list) {
            for (Object rawMatch : list) {
                Map<String, Object> match = object(rawMatch);
                matches.add(new SeedFeatureMatch(
                    string(match.get("feature"), "unknown"),
                    string(match.get("dimension"), "overworld"),
                    integer(match.get("x"), 0),
                    integer(match.get("y"), 0),
                    integer(match.get("z"), 0),
                    number(match.get("distance"), 0.0D),
                    bool(match.get("required"), false)
                ));
            }
        }
        return new SeedSearchResult(
            longValue(root.get("seed"), 0L),
            integer(root.get("score"), 0),
            bool(root.get("complete"), true),
            matches,
            longValue(root.get("durationMillis"), 0L),
            string(root.get("source"), "cubiomes")
        );
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> object(Object value) {
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        throw new SeedSearchException("Expected JSON object in seedfinder output.");
    }

    private static String string(Object value, String fallback) {
        return value instanceof String string ? string : fallback;
    }

    private static boolean bool(Object value, boolean fallback) {
        return value instanceof Boolean bool ? bool : fallback;
    }

    private static int integer(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        return fallback;
    }

    private static long longValue(Object value, long fallback) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return fallback;
    }

    private static double number(Object value, double fallback) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return fallback;
    }

    record ParsedSeedSearch(SeedSearchResult best, List<SeedSearchResult> candidates, boolean timeout, String message) {
    }
}
