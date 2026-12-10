package com.otto.djgun;

import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;

/** Defers callbacks that can load chunks until the outermost chunk update has finished. */
public final class ChunkUpdateCleanup {
    private static final ThreadLocal<Pending> UPDATES = ThreadLocal.withInitial(Pending::new);

    private ChunkUpdateCleanup() {}

    public static void begin() {
        UPDATES.get().depth++;
    }

    public static void end(boolean completed) {
        Pending pending = UPDATES.get();
        if (--pending.depth != 0 || !completed || pending.draining || pending.drivers.isEmpty()) return;

        // Finishing one driver can load chunks and enqueue other drivers. Drain them in order without recursion.
        pending.draining = true;
        try {
            MobDriver driver;
            while ((driver = pending.drivers.pollFirst()) != null) {
                try {
                    driver.disposeDonor();
                } catch (RuntimeException ex) {
                    LogUtils.getLogger().warn("Error stopping AI source after chunk updates", ex);
                }
            }
        } finally {
            pending.draining = false;
        }
    }

    static boolean defer(MobDriver driver) {
        Pending pending = UPDATES.get();
        if (pending.depth == 0) return false;
        pending.drivers.addLast(driver);
        return true;
    }

    private static final class Pending {
        private final ArrayDeque<MobDriver> drivers = new ArrayDeque<>();
        private int depth;
        private boolean draining;
    }
}
