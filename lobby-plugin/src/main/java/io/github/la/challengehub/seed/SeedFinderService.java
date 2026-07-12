package io.github.la.challengehub.seed;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface SeedFinderService {
    CompletableFuture<SeedSearchResult> findSeed(UUID ownerUuid, SeedSearchCriteria criteria);

    default boolean isAvailable() {
        return true;
    }

    default void cancel(UUID ownerUuid) {
    }

    default void shutdown() {
    }
}
