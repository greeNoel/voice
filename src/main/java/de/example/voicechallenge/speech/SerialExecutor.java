package de.example.voicechallenge.speech;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/**
 * Fuehrt die Aufgaben EINES Spielers nacheinander auf dem gemeinsamen
 * Thread-Pool aus (Decoder und Recognizer sind nicht thread-sicher).
 * Verschiedene Spieler laufen parallel.
 */
final class SerialExecutor implements Executor {

    private final Queue<Runnable> tasks = new ArrayDeque<>();
    private final Executor executor;
    private Runnable active;

    SerialExecutor(Executor executor) {
        this.executor = executor;
    }

    @Override
    public synchronized void execute(Runnable task) {
        tasks.add(() -> {
            try {
                task.run();
            } finally {
                scheduleNext();
            }
        });
        if (active == null) {
            scheduleNext();
        }
    }

    private synchronized void scheduleNext() {
        active = tasks.poll();
        if (active != null) {
            try {
                executor.execute(active);
            } catch (RejectedExecutionException e) {
                // Pool wird gerade beendet (Server stoppt)
                tasks.clear();
                active = null;
            }
        }
    }
}
