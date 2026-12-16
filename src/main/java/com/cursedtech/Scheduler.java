package com.cursedtech;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.IntConsumer;

public final class Scheduler {
    private static final class Task {
        int ticks;
        final Runnable action;
        Task(int ticks, Runnable action) { this.ticks = ticks; this.action = action; }
    }

    private static final List<Task> TASKS = new ArrayList<>();
    private static final List<Task> PENDING = new ArrayList<>();

    private Scheduler() {}

    public static void later(int ticks, Runnable action) {
        PENDING.add(new Task(Math.max(1, ticks), com.cursedtech.ability.TechniqueEngine.scoped(action)));
    }

    /** Runs action(i) for i in [0, times) every interval ticks, first run after 1 tick. */
    public static void repeat(int times, int interval, IntConsumer action) {
        for (int i = 0; i < times; i++) {
            final int k = i;
            later(1 + i * interval, () -> action.accept(k));
        }
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            TASKS.addAll(PENDING);
            PENDING.clear();
            Iterator<Task> it = TASKS.iterator();
            while (it.hasNext()) {
                Task t = it.next();
                if (--t.ticks <= 0) {
                    it.remove();
                    try {
                        t.action.run();
                    } catch (Exception e) {
                        CursedTech.LOGGER.error("Scheduled task failed", e);
                    }
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            TASKS.clear();
            PENDING.clear();
            com.cursedtech.combat.TechniqueClashEngine.clearLines();
        });
    }
}
