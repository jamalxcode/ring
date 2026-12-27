package company.sala.ring;

import java.io.InterruptedIOException;
import java.util.concurrent.TimeUnit;

/** Cooperative cancellation with a monotonic wall-time deadline and an atomic commit boundary. */
final class JobControl {
    private final long deadline;
    private boolean canceled, committing;
    private String reason = "Canceled.";
    private Runnable abort;

    JobControl(long timeoutMs) {
        deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
    }

    synchronized void check() throws InterruptedIOException {
        if (!committing && (canceled || Thread.currentThread().isInterrupted() ||
                System.nanoTime() - deadline >= 0)) {
            throw new InterruptedIOException(canceled ? reason :
                    Thread.currentThread().isInterrupted() ? "Canceled." : "Operation timed out.");
        }
    }

    synchronized boolean beginCommit() throws InterruptedIOException {
        check();
        committing = true;
        abort = null;
        return true;
    }

    synchronized boolean isCommitting() { return committing; }

    /** Abort callbacks run off the UI thread, since closing a provider or socket can itself block. */
    void setAbort(Runnable action) {
        boolean run;
        synchronized (this) {
            run = canceled && !committing;
            if (!run && !committing) abort = action;
        }
        if (run) abortAsync(action);
    }

    synchronized void clearAbort() { abort = null; }

    boolean cancel(String message) {
        Runnable action;
        synchronized (this) {
            if (committing || canceled) return false;
            canceled = true;
            reason = message;
            action = abort;
            abort = null;
        }
        abortAsync(action);
        return true;
    }

    private static void abortAsync(Runnable action) {
        if (action == null) return;
        Thread thread = new Thread(() -> {
            try { action.run(); } catch (RuntimeException ignored) {}
        }, "ring-cancel");
        thread.setDaemon(true);
        thread.start();
    }
}
