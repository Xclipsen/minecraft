package io.github.la.challengehub.seed;

import java.util.List;

public record SeedSearchResult(
    long seed,
    int score,
    boolean complete,
    List<SeedFeatureMatch> matches,
    long durationMillis,
    String source
) {
    public SeedSearchResult {
        matches = matches == null ? List.of() : List.copyOf(matches);
        source = source == null || source.isBlank() ? "unknown" : source;
    }

    public SeedSearchResult withMatches(List<SeedFeatureMatch> matches) {
        return new SeedSearchResult(this.seed, this.score, this.complete, matches, this.durationMillis, this.source);
    }

    public String matchesMetadata() {
        if (this.matches.isEmpty()) {
            return "";
        }
        return String.join(";", this.matches.stream().map(SeedFeatureMatch::toMetadataString).toList());
    }
}
