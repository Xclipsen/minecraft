package io.github.la.challengehub.seed;

import java.util.List;
import java.util.OptionalLong;

public record SeedSearchResult(
    long seed,
    OptionalLong netherSeed,
    int score,
    boolean complete,
    List<SeedFeatureMatch> matches,
    long durationMillis,
    String source
) {
    public SeedSearchResult {
        netherSeed = netherSeed == null ? OptionalLong.empty() : netherSeed;
        matches = matches == null ? List.of() : List.copyOf(matches);
        source = source == null || source.isBlank() ? "unknown" : source;
    }

    public SeedSearchResult(long seed, int score, boolean complete, List<SeedFeatureMatch> matches, long durationMillis, String source) {
        this(seed, OptionalLong.empty(), score, complete, matches, durationMillis, source);
    }

    public SeedSearchResult withMatches(List<SeedFeatureMatch> matches) {
        return new SeedSearchResult(this.seed, this.netherSeed, this.score, this.complete, matches, this.durationMillis, this.source);
    }

    public String matchesMetadata() {
        if (this.matches.isEmpty()) {
            return "";
        }
        return String.join(";", this.matches.stream().map(SeedFeatureMatch::toMetadataString).toList());
    }
}
