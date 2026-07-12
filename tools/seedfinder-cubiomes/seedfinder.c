#include "finders.h"
#include "generator.h"
#include "biomes.h"
#include "util.h"

#include <errno.h>
#include <inttypes.h>
#include <limits.h>
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#ifndef _WIN32
#include <unistd.h>
#endif

#define MAX_MATCHES 12
#define MAX_CANDIDATES 16

typedef struct
{
    int village;
    int lava_pool;
    int ruined_portal;
    int ocean;
    int good_nether;
    int spawn_radius;
    int village_radius;
    int structure_radius;
    int lava_radius;
    int nether_radius;
    int timeout_seconds;
    int candidates;
    int mc;
    uint64_t start_seed;
    int has_start_seed;
} Options;

typedef struct
{
    const char *feature;
    const char *dimension;
    int x;
    int y;
    int z;
    double distance;
    int required;
} Match;

typedef struct
{
    uint64_t seed;
    int score;
    int complete;
    int match_count;
    Match matches[MAX_MATCHES];
} Candidate;

static void usage(FILE *out)
{
    fprintf(out,
        "usage: seedfinder [--minecraft-version 1.21] [--village] [--lava-pool]\n"
        "                  [--ruined-portal] [--ocean] [--good-nether]\n"
        "                  [--spawn-radius n] [--village-radius n] [--structure-radius n]\n"
        "                  [--lava-radius n] [--nether-radius n]\n"
        "                  [--timeout seconds] [--candidates n]\n");
}

static int parse_int(const char *value, int min, int max, int *out)
{
    char *end = NULL;
    errno = 0;
    long parsed = strtol(value, &end, 10);
    if (errno != 0 || end == value || *end != '\0' || parsed < min || parsed > max)
    {
        return 0;
    }
    *out = (int) parsed;
    return 1;
}

static int parse_u64(const char *value, uint64_t *out)
{
    char *end = NULL;
    errno = 0;
    unsigned long long parsed = strtoull(value, &end, 10);
    if (errno != 0 || end == value || *end != '\0')
    {
        return 0;
    }
    *out = (uint64_t) parsed;
    return 1;
}

static int parse_args(int argc, char **argv, Options *options)
{
    options->spawn_radius = 384;
    options->village_radius = 50;
    options->structure_radius = 512;
    options->lava_radius = 256;
    options->nether_radius = 512;
    options->timeout_seconds = 120;
    options->candidates = 1;
    options->mc = str2mc("1.21");

    for (int i = 1; i < argc; i++)
    {
        const char *arg = argv[i];
        if (!strcmp(arg, "--help") || !strcmp(arg, "-h"))
        {
            usage(stdout);
            exit(0);
        }
        if (!strcmp(arg, "--village"))
        {
            options->village = 1;
        }
        else if (!strcmp(arg, "--lava-pool"))
        {
            options->lava_pool = 1;
        }
        else if (!strcmp(arg, "--ruined-portal"))
        {
            options->ruined_portal = 1;
        }
        else if (!strcmp(arg, "--ocean"))
        {
            options->ocean = 1;
        }
        else if (!strcmp(arg, "--good-nether"))
        {
            options->good_nether = 1;
        }
        else if (!strcmp(arg, "--minecraft-version") && i + 1 < argc)
        {
            int mc = str2mc(argv[++i]);
            if (mc == MC_UNDEF)
            {
                fprintf(stderr, "unsupported minecraft version: %s\n", argv[i]);
                return 0;
            }
            options->mc = mc;
        }
        else if (!strcmp(arg, "--spawn-radius") && i + 1 < argc)
        {
            if (!parse_int(argv[++i], 16, 4096, &options->spawn_radius))
            {
                fprintf(stderr, "invalid spawn radius\n");
                return 0;
            }
        }
        else if (!strcmp(arg, "--structure-radius") && i + 1 < argc)
        {
            if (!parse_int(argv[++i], 16, 8192, &options->structure_radius))
            {
                fprintf(stderr, "invalid structure radius\n");
                return 0;
            }
        }
        else if (!strcmp(arg, "--village-radius") && i + 1 < argc)
        {
            if (!parse_int(argv[++i], 16, 512, &options->village_radius))
            {
                fprintf(stderr, "invalid village radius\n");
                return 0;
            }
        }
        else if (!strcmp(arg, "--lava-radius") && i + 1 < argc)
        {
            if (!parse_int(argv[++i], 16, 2048, &options->lava_radius))
            {
                fprintf(stderr, "invalid lava radius\n");
                return 0;
            }
        }
        else if (!strcmp(arg, "--nether-radius") && i + 1 < argc)
        {
            if (!parse_int(argv[++i], 16, 4096, &options->nether_radius))
            {
                fprintf(stderr, "invalid nether radius\n");
                return 0;
            }
        }
        else if (!strcmp(arg, "--timeout") && i + 1 < argc)
        {
            if (!parse_int(argv[++i], 1, 3600, &options->timeout_seconds))
            {
                fprintf(stderr, "invalid timeout\n");
                return 0;
            }
        }
        else if (!strcmp(arg, "--candidates") && i + 1 < argc)
        {
            if (!parse_int(argv[++i], 1, MAX_CANDIDATES, &options->candidates))
            {
                fprintf(stderr, "invalid candidate count\n");
                return 0;
            }
        }
        else if (!strcmp(arg, "--start-seed") && i + 1 < argc)
        {
            if (!parse_u64(argv[++i], &options->start_seed))
            {
                fprintf(stderr, "invalid start seed\n");
                return 0;
            }
            options->has_start_seed = 1;
        }
        else
        {
            fprintf(stderr, "unknown or incomplete argument: %s\n", arg);
            return 0;
        }
    }
    return 1;
}

static uint64_t splitmix64(uint64_t *state)
{
    uint64_t z = (*state += 0x9e3779b97f4a7c15ULL);
    z = (z ^ (z >> 30)) * 0xbf58476d1ce4e5b9ULL;
    z = (z ^ (z >> 27)) * 0x94d049bb133111ebULL;
    return z ^ (z >> 31);
}

static double monotonic_seconds(void)
{
    struct timespec ts;
#ifdef CLOCK_MONOTONIC
    clock_gettime(CLOCK_MONOTONIC, &ts);
#else
    timespec_get(&ts, TIME_UTC);
#endif
    return (double) ts.tv_sec + (double) ts.tv_nsec / 1000000000.0;
}

static int floor_div(int a, int b)
{
    int q = a / b;
    int r = a % b;
    return (r != 0 && ((r < 0) != (b < 0))) ? q - 1 : q;
}

static double distance2d(int x1, int z1, int x2, int z2)
{
    double dx = (double) x1 - (double) x2;
    double dz = (double) z1 - (double) z2;
    return sqrt(dx * dx + dz * dz);
}

static int add_match(Candidate *candidate, const char *feature, const char *dimension, int x, int y, int z, double distance, int required)
{
    if (candidate->match_count >= MAX_MATCHES)
    {
        return 0;
    }
    Match *match = &candidate->matches[candidate->match_count++];
    match->feature = feature;
    match->dimension = dimension;
    match->x = x;
    match->y = y;
    match->z = z;
    match->distance = distance;
    match->required = required;
    return 1;
}

static int nearest_structure(Generator *generator, int struct_type, int mc, uint64_t seed, Pos center, int radius, const char *feature, const char *dimension, int required, Candidate *candidate)
{
    StructureConfig config;
    if (!getStructureConfig(struct_type, mc, &config))
    {
        return 0;
    }

    int region_blocks = config.regionSize * 16;
    int min_reg_x = floor_div(center.x - radius, region_blocks);
    int max_reg_x = floor_div(center.x + radius, region_blocks);
    int min_reg_z = floor_div(center.z - radius, region_blocks);
    int max_reg_z = floor_div(center.z + radius, region_blocks);
    int found = 0;
    Pos best = {0, 0};
    double best_distance = (double) INT_MAX;

    for (int reg_x = min_reg_x; reg_x <= max_reg_x; reg_x++)
    {
        for (int reg_z = min_reg_z; reg_z <= max_reg_z; reg_z++)
        {
            Pos pos;
            if (!getStructurePos(struct_type, mc, seed, reg_x, reg_z, &pos))
            {
                continue;
            }
            double distance = distance2d(center.x, center.z, pos.x, pos.z);
            if (distance > (double) radius || distance >= best_distance)
            {
                continue;
            }
            if (!isViableStructurePos(struct_type, generator, pos.x, pos.z, 0))
            {
                continue;
            }
            found = 1;
            best = pos;
            best_distance = distance;
        }
    }

    if (!found)
    {
        return 0;
    }
    add_match(candidate, feature, dimension, best.x, 64, best.z, best_distance, required);
    candidate->score += required ? 100 : 35;
    candidate->score += (int) fmax(0.0, ((double) radius - best_distance) / 8.0);
    return 1;
}

static int nearest_ocean(Generator *generator, Pos center, int radius, Candidate *candidate)
{
    int found = 0;
    int best_x = 0;
    int best_z = 0;
    int best_id = none;
    double best_distance = (double) INT_MAX;
    int step = 16;

    for (int z = center.z - radius; z <= center.z + radius; z += step)
    {
        for (int x = center.x - radius; x <= center.x + radius; x += step)
        {
            double distance = distance2d(center.x, center.z, x, z);
            if (distance > (double) radius || distance >= best_distance)
            {
                continue;
            }
            int biome_id = getBiomeAt(generator, 1, x, 63, z);
            if (!isOceanic(biome_id))
            {
                continue;
            }
            found = 1;
            best_x = x;
            best_z = z;
            best_id = biome_id;
            best_distance = distance;
        }
    }

    if (!found)
    {
        return 0;
    }
    (void) best_id;
    add_match(candidate, "ocean", "overworld", best_x, 63, best_z, best_distance, 1);
    candidate->score += 100 + (int) fmax(0.0, ((double) radius - best_distance) / 8.0);
    return 1;
}

static int evaluate_seed(const Options *options, uint64_t seed, Candidate *candidate)
{
    memset(candidate, 0, sizeof(*candidate));
    candidate->seed = seed;
    candidate->complete = 1;

    Generator overworld;
    setupGenerator(&overworld, options->mc, 0);
    applySeed(&overworld, DIM_OVERWORLD, seed);
    Pos spawn = estimateSpawn(&overworld, NULL);
    add_match(candidate, "spawn", "overworld", spawn.x, 64, spawn.z, 0.0, 0);

    if (options->village && !nearest_structure(&overworld, Village, options->mc, seed, spawn, options->village_radius, "village", "overworld", 1, candidate))
    {
        return 0;
    }
    if (options->ruined_portal && !nearest_structure(&overworld, Ruined_Portal, options->mc, seed, spawn, options->structure_radius, "ruined_portal", "overworld", 1, candidate))
    {
        return 0;
    }
    if (options->ocean && !nearest_ocean(&overworld, spawn, options->spawn_radius, candidate))
    {
        return 0;
    }

    if (options->lava_pool)
    {
        add_match(candidate, "lava_pool_candidate", "overworld", spawn.x, 63, spawn.z, 0.0, 1);
        candidate->score += 20;
    }

    if (options->good_nether)
    {
        Generator nether;
        setupGenerator(&nether, options->mc, 0);
        applySeed(&nether, DIM_NETHER, seed);
        Pos nether_spawn = {floor_div(spawn.x, 8), floor_div(spawn.z, 8)};
        nearest_structure(&nether, Fortress, options->mc, seed, nether_spawn, options->nether_radius, "fortress", "nether", 0, candidate);
        nearest_structure(&nether, Bastion, options->mc, seed, nether_spawn, options->nether_radius, "bastion", "nether", 0, candidate);
    }

    return 1;
}

static int compare_candidates(const void *left, const void *right)
{
    const Candidate *a = (const Candidate *) left;
    const Candidate *b = (const Candidate *) right;
    return b->score - a->score;
}

static void print_match(const Match *match)
{
    printf("{\"feature\":\"%s\",\"dimension\":\"%s\",\"x\":%d,\"y\":%d,\"z\":%d,\"distance\":%.2f,\"required\":%s}",
        match->feature,
        match->dimension,
        match->x,
        match->y,
        match->z,
        match->distance,
        match->required ? "true" : "false");
}

static void print_candidate(const Candidate *candidate)
{
    printf("{\"seed\":%" PRId64 ",\"score\":%d,\"complete\":%s,\"matches\":[",
        (int64_t) candidate->seed,
        candidate->score,
        candidate->complete ? "true" : "false");
    for (int i = 0; i < candidate->match_count; i++)
    {
        if (i > 0)
        {
            putchar(',');
        }
        print_match(&candidate->matches[i]);
    }
    printf("],\"source\":\"cubiomes\"}");
}

static void print_result(const Candidate *candidates, int count, double duration_millis)
{
    const Candidate *best = &candidates[0];
    printf("{\"seed\":%" PRId64 ",\"score\":%d,\"complete\":%s,\"durationMillis\":%.0f,\"source\":\"cubiomes\",\"matches\":[",
        (int64_t) best->seed,
        best->score,
        best->complete ? "true" : "false",
        duration_millis);
    for (int i = 0; i < best->match_count; i++)
    {
        if (i > 0)
        {
            putchar(',');
        }
        print_match(&best->matches[i]);
    }
    printf("],\"candidates\":[");
    for (int i = 0; i < count; i++)
    {
        if (i > 0)
        {
            putchar(',');
        }
        print_candidate(&candidates[i]);
    }
    printf("]}\n");
}

int main(int argc, char **argv)
{
    Options options = {0};
    if (!parse_args(argc, argv, &options))
    {
        usage(stderr);
        return 64;
    }

    uint64_t state = options.has_start_seed ? options.start_seed : (uint64_t) time(NULL) ^ 0x6a09e667f3bcc909ULL;
#ifndef _WIN32
    state ^= ((uint64_t) getpid()) << 32;
#endif

    Candidate candidates[MAX_CANDIDATES];
    int candidate_count = 0;
    double started = monotonic_seconds();
    double deadline = started + (double) options.timeout_seconds;

    while (monotonic_seconds() < deadline)
    {
        uint64_t seed = splitmix64(&state);
        Candidate candidate;
        if (!evaluate_seed(&options, seed, &candidate))
        {
            continue;
        }
        candidates[candidate_count++] = candidate;
        qsort(candidates, (size_t) candidate_count, sizeof(Candidate), compare_candidates);
        if (candidate_count >= options.candidates)
        {
            break;
        }
    }

    double duration_millis = (monotonic_seconds() - started) * 1000.0;
    if (candidate_count == 0)
    {
        printf("{\"timeout\":true,\"durationMillis\":%.0f,\"source\":\"cubiomes\",\"message\":\"No seed matched before timeout.\"}\n", duration_millis);
        return 2;
    }

    print_result(candidates, candidate_count, duration_millis);
    return 0;
}
