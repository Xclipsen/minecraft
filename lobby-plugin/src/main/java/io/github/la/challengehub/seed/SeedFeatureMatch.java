package io.github.la.challengehub.seed;

public record SeedFeatureMatch(
    String feature,
    String dimension,
    int x,
    int y,
    int z,
    double distance,
    boolean required
) {
    public String toMetadataString() {
        return this.feature + "@" + this.dimension + "(" + this.x + "," + this.y + "," + this.z + ";d=" + Math.round(this.distance) + ";required=" + this.required + ")";
    }
}
