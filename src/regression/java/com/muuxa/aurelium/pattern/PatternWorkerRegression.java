package com.muuxa.aurelium.pattern;

import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;

/** Exercises the real scheduler's main-thread pump without starting a Minecraft server. */
final class PatternWorkerRegression {
    static void run() throws Exception {
        Class<?> jobType = Class.forName(PatternToolWorker.class.getName() + "$Job");
        Constructor<?> constructor = jobType.getDeclaredConstructor(
                PatternToolWorker.Step.class, String.class, String.class, int.class);
        constructor.setAccessible(true);
        Method advance = PatternToolWorker.class.getDeclaredMethod(
                "advance", ServerPlayer.class, UUID.class, jobType, int.class);
        advance.setAccessible(true);
        Field jobsField = PatternToolWorker.class.getDeclaredField("JOBS");
        jobsField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<UUID, Object> jobs = (Map<UUID, Object>) jobsField.get(null);
        UUID id = UUID.randomUUID();
        int[] calls = new int[3];
        PatternToolWorker.Step step = new PatternToolWorker.Step() {
            public PatternToolWorker.Progress tick(ServerPlayer player, int min, long deadline) {
                calls[0]++;
                return calls[0] == 1 ? PatternToolWorker.Progress.WAITING : PatternToolWorker.Progress.DONE;
            }
            public void finish() { calls[1]++; }
        };
        try {
            Object job = constructor.newInstance(step, "test", null, 1);
            jobs.put(id, job);
            advance.invoke(null, null, id, job, 100);
            check(calls[0] == 1 && calls[1] == 0, "Initial interaction did not advance immediately");
            field(jobType, "waiting").set(job, true);
            field(jobType, "apply").set(job, (Runnable) () -> calls[2]++);
            // A result ready in the same tick must not wait for a Post event.
            advance.invoke(null, null, id, job, 100);
            advance.invoke(null, null, id, job, 100);
            check(calls[0] == 2 && calls[1] == 1 && calls[2] == 1 && !jobs.containsKey(id),
                    "Same-tick completion must apply/finish exactly once");

            Object limited = constructor.newInstance(step, "limited", null, 1);
            jobs.put(id, limited);
            field(jobType, "sliceTick").set(limited, 200);
            field(jobType, "sliceRemaining").set(limited, 0L);
            field(jobType, "waiting").set(limited, true);
            field(jobType, "apply").set(limited, (Runnable) () -> calls[2]++);
            advance.invoke(null, null, id, limited, 200);
            check(calls[2] == 1 && calls[0] == 2, "Wakeup reset an exhausted per-tick budget");
            advance.invoke(null, null, id, limited, 201);
            check(calls[2] == 2 && calls[1] == 2 && !jobs.containsKey(id),
                    "Next tick did not resume the retained result");

            Object replacement = constructor.newInstance(step, "replacement", null, 1);
            jobs.put(id, replacement);
            advance.invoke(null, null, id, limited, 202);
            check(jobs.get(id) == replacement && calls[1] == 2,
                    "Stale wakeup touched the replacement job");
        } finally {
            jobs.remove(id);
        }
        System.out.println("PASS: immediate/same-tick advancement, once-only apply/cleanup, shared budget and stale wakeups");
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
