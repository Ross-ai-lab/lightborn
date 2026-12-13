package lightborn;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Runs delayed actions on the server thread (meteor impacts, boss telegraphs, test steps). */
public final class Scheduler {
    private Scheduler() {}

    private record Task(long at, Runnable action, CastContext.Cast cast) {}

    private static final List<Task> TASKS = new ArrayList<>();
    private static long tick;
    /** Delayed actions that threw; the self-test checks none of the boss moves add to it. */
    static int failures;

    public static long now() {
        return tick;
    }

    public static void later(int ticks, Runnable action) {
        TASKS.add(new Task(tick + Math.max(1, ticks), action, CastContext.elemental()));
    }

    /** Called once per server tick. */
    static void tick() {
        tick++;
        List<Task> due = new ArrayList<>();
        for (Iterator<Task> it = TASKS.iterator(); it.hasNext(); ) {
            Task t = it.next();
            if (t.at() <= tick) {
                due.add(t);
                it.remove();
            }
        }
        for (Task t : due) {
            try {
                if (t.cast() == null) t.action().run();
                else CastContext.resume(t.cast(), t.action());
            } catch (RuntimeException e) {
                failures++;
                Lightborn.LOG.error("Scheduled task failed", e);
            }
        }
    }

    static void clear() {
        TASKS.clear();
    }
}
