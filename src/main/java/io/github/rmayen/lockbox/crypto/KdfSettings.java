package io.github.rmayen.lockbox.crypto;

/** Argon2id cost settings. An instance can only hold values inside the limits below. */
public record KdfSettings(int memoryKib, int iterations, int parallelism) {

    public static final int MIN_MEMORY_KIB = 8 * 1024;
    public static final int MAX_MEMORY_KIB = 256 * 1024;
    public static final int MAX_ITERATIONS = 10;
    public static final int MAX_PARALLELISM = 8;

    /** The second recommended option in RFC 9106: 64 MiB, 3 passes, 4 lanes. */
    public static final KdfSettings DEFAULT = new KdfSettings(64 * 1024, 3, 4);

    public KdfSettings {
        requireRange("memory", memoryKib, MIN_MEMORY_KIB, MAX_MEMORY_KIB);
        requireRange("iterations", iterations, 1, MAX_ITERATIONS);
        requireRange("parallelism", parallelism, 1, MAX_PARALLELISM);
    }

    private static void requireRange(String name, int value, int min, int max) {
        if (value < min || value > max) {
            throw new IllegalArgumentException("Argon2 " + name + " is outside the allowed range");
        }
    }
}
