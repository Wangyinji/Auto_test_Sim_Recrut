package fr.isep.coursetests.support;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;

/** Waits for background work by checking its state, never with one fixed delay. */
public final class Wait {
    private static final Duration LIMIT = Duration.ofSeconds(45);

    private Wait() { }

    public static <T> T until(String expectation, Supplier<T> check) {
        Instant end = Instant.now().plus(LIMIT);
        while (true) {
            T value = check.get();
            if (value != null) return value;
            if (Instant.now().isAfter(end)) throw new AssertionError("Timed out waiting for " + expectation);
            try { Thread.sleep(300); }
            catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(error);
            }
        }
    }
}
