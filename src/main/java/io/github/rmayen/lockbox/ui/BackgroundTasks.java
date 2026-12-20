package io.github.rmayen.lockbox.ui;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javafx.application.Platform;

/**
 * Runs slow work away from the JavaFX thread and hands the result back to it. There is one worker, so
 * jobs run in the order they were given: a save always finishes before the lock that follows it.
 */
final class BackgroundTasks implements AutoCloseable {

    private final ExecutorService worker = Executors.newSingleThreadExecutor(
            job -> new Thread(job, "lockbox-worker"));

    <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onFailure) {
        worker.execute(() -> {
            try {
                T result = work.call();
                Platform.runLater(() -> onSuccess.accept(result));
            } catch (Exception | OutOfMemoryError e) {
                Platform.runLater(() -> onFailure.accept(e));
            }
        });
    }

    void run(Runnable work) {
        worker.execute(work);
    }

    /** Waits for a save in progress. */
    @Override
    public void close() {
        worker.close();
    }
}
