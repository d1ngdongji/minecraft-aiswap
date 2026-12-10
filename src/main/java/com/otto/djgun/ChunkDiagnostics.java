package com.otto.djgun;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.stream.Collectors;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.fml.CrashReportCallables;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class ChunkDiagnostics {
    private static final boolean ENABLED = Boolean.parseBoolean(System.getProperty("aiswap.chunkDiagnostics", "false"));
    private static final int RECENT_LIMIT = 24;
    private static final int ANOMALY_LIMIT = 16;
    private static final int REQUEST_SAMPLES_PER_TICK = 4;
    private static final StackWalker WALKER = StackWalker.getInstance();
    private static final ThreadLocal<UpdateStack> UPDATES = ThreadLocal.withInitial(UpdateStack::new);
    private static volatile Session session;

    private ChunkDiagnostics() {}

    static void registerReport() {
        CrashReportCallables.registerCrashCallable("AISwap chunk diagnostics", ChunkDiagnostics::report,
            () -> session != null);
    }

    static void starting(ServerAboutToStartEvent event) {
        if (ENABLED) session = new Session(event.getServer());
    }

    static void tick(ServerTickEvent.Pre event) {
        Session current = session;
        if (current == null || current.server != event.getServer()) return;
        var players = current.server.getPlayerList();
        current.tick = current.server.getTickCount();
        current.playerCount = players.getPlayerCount();
        current.viewDistance = players.getViewDistance();
        current.simulationDistance = players.getSimulationDistance();
    }

    static void stopped(ServerStoppedEvent event) {
        Session current = session;
        if (current != null && current.server == event.getServer()) {
            session = null;
            UPDATES.remove();
        }
    }

    static void rerolled(MinecraftServer server, long count, long rounds, String cause) {
        Session current = session;
        if (current != null && current.server == server) {
            current.lastReroll = "tick=" + server.getTickCount() + " count=" + count + " rounds=" + rounds
                + " cause=" + cause + " mode=" + AISwapRules.randomMode(server.getGameRules()).commandName();
        }
    }

    static void assignmentsRefreshed(MinecraftServer server, String mode, int candidates) {
        Session current = session;
        if (current != null && current.server == server) {
            current.lastRefresh = "tick=" + server.getTickCount() + " mode=" + mode + " candidates=" + candidates;
        }
    }

    public static boolean active() {
        return session != null;
    }

    public static void enterUpdate(DistanceManager manager, int queued) {
        Session current = session;
        UpdateStack stack = UPDATES.get();
        Update outer = stack.find(manager);
        int depth = stack.depth;
        stack.push(manager, queued);
        if (current != null && depth > 0) {
            boolean sameManager = outer != null;
            current.recordNested(sameManager, "manager=" + managerId(manager) + " queued=" + queued + " outer="
                + (sameManager ? outer.describe() : stack.frames.get(depth - 1).describe()) + " caller=" + callers());
        }
    }

    public static void exitUpdate() {
        UPDATES.get().pop();
    }

    public static void holder(ChunkHolder holder, boolean futures, int queued) {
        if (session == null) return;
        Update update = UPDATES.get().current();
        if (update != null) {
            String phase = futures ? "updateFutures" : "updateHighestAllowedStatus";
            if (!phase.equals(update.phase)) {
                update.phase = phase;
                update.queuedAtPhaseStart = queued;
                update.holdersVisited = 0;
            }
            update.holder = holder.getPos();
            update.ticketLevel = holder.getTicketLevel();
            update.inHolder = true;
            update.holdersVisited++;
        }
    }

    public static void holderReturned() {
        if (session == null) return;
        Update update = UPDATES.get().current();
        if (update != null) update.inHolder = false;
    }

    public static void clearingQueue(DistanceManager manager, int queued) {
        Session current = session;
        if (current == null) return;
        UpdateStack stack = UPDATES.get();
        if (stack.hasOuterHolder(manager, true)) {
            current.recordQueueChange("clear", "manager=" + managerId(manager) + " queued=" + queued);
        }
    }

    public static void queuedHolder(DistanceManager manager, long chunk, int ticketLevel) {
        Session current = session;
        if (current == null) return;
        boolean offThread = !current.server.isSameThread();
        if (offThread || UPDATES.get().hasOuterHolder(manager, false)) {
            current.recordQueueChange("add", "manager=" + managerId(manager) + " chunk=" + ChunkPos.unpack(chunk)
                + " ticketLevel=" + ticketLevel + " offServerThread=" + offThread);
        }
    }

    public static void updateFailed(int queued, Throwable error) {
        Session current = session;
        Update update = UPDATES.get().current();
        if (current != null && update != null) {
            current.lastFailure = "tick=" + current.tick + " thread=" + Thread.currentThread().getName()
                + " queuedAtFailure=" + queued + " " + update.describe() + " error=" + error.getClass().getName();
        }
    }

    public static void requested(ServerLevel level, DistanceManager manager, int x, int z, ChunkStatus status,
                                 boolean loadOrGenerate, boolean waiting) {
        Session current = session;
        if (current == null) return;
        Update update = UPDATES.get().current();
        String detail = "dimension=" + level.dimension().identifier() + " chunk=[" + x + ", " + z + "]"
            + " status=" + status + " loadOrGenerate=" + loadOrGenerate + " manager=" + managerId(manager)
            + (update == null ? "" : " outer=" + update.describe());
        String summary = (waiting ? "waiting for chunk " : "synchronous chunk load ") + detail;
        if (!current.noteRequest(waiting, update != null, summary)) return;
        String driver = MobDriver.activeDiagnostic();
        current.recordRequest(update != null, summary + (driver == null ? "" : " " + driver) + " caller=" + callers());
    }

    private static String callers() {
        return WALKER.walk(frames -> frames.filter(frame -> !frame.getClassName().equals(ChunkDiagnostics.class.getName())
                && !frame.getClassName().startsWith(ChunkDiagnostics.class.getName() + "$")
                && !frame.getMethodName().contains("$aiswap$"))
            .limit(12).map(frame -> frame.getClassName() + "." + frame.getMethodName() + ":" + frame.getLineNumber())
            .collect(Collectors.joining(" <- ")));
    }

    private static String managerId(DistanceManager manager) {
        return Integer.toHexString(System.identityHashCode(manager));
    }

    private static String report() {
        Session current = session;
        return current == null ? "No active server" : current.report();
    }

    private static final class UpdateStack {
        private final ArrayList<Update> frames = new ArrayList<>();
        private int depth;

        private void push(DistanceManager manager, int queued) {
            if (depth == frames.size()) frames.add(new Update());
            frames.get(depth++).reset(manager, queued);
        }

        private void pop() {
            Update update = frames.get(--depth);
            update.manager = null;
            update.holder = null;
        }

        private Update current() {
            return depth == 0 ? null : frames.get(depth - 1);
        }

        private Update find(DistanceManager manager) {
            for (int i = depth - 1; i >= 0; i--) {
                if (frames.get(i).manager == manager) return frames.get(i);
            }
            return null;
        }

        private boolean hasOuterHolder(DistanceManager manager, boolean excludeCurrent) {
            for (int i = depth - (excludeCurrent ? 2 : 1); i >= 0; i--) {
                Update update = frames.get(i);
                if (update.manager == manager && update.inHolder) return true;
            }
            return false;
        }
    }

    private static final class Update {
        private DistanceManager manager;
        private int queuedAtEntry;
        private int queuedAtPhaseStart;
        private int holdersVisited;
        private String phase;
        private ChunkPos holder;
        private int ticketLevel;
        private boolean inHolder;

        private void reset(DistanceManager manager, int queued) {
            this.manager = manager;
            queuedAtEntry = queued;
            queuedAtPhaseStart = queued;
            holdersVisited = 0;
            phase = "ticket propagation";
            holder = null;
            inHolder = false;
        }

        private String describe() {
            return "manager=" + managerId(manager) + " queuedAtEntry=" + queuedAtEntry + " phase=" + phase
                + " queuedAtPhaseStart=" + queuedAtPhaseStart + " holdersVisitedInPhase=" + holdersVisited
                + (holder == null ? "" : " lastHolder=" + holder
                + " ticketLevel=" + ticketLevel + " insideHolder=" + inHolder);
        }
    }

    private static final class Session {
        private final MinecraftServer server;
        private final Deque<String> recent = new ArrayDeque<>();
        private final Deque<String> anomalies = new ArrayDeque<>();
        private volatile int tick;
        private volatile int playerCount;
        private volatile int viewDistance;
        private volatile int simulationDistance;
        private volatile String lastReroll = "none";
        private volatile String lastRefresh = "none";
        private volatile String lastFailure = "none";
        private long syncLoads;
        private long waits;
        private long requestsInsideUpdates;
        private long nestedUpdates;
        private long sameManagerReentries;
        private long queueChanges;
        private int sampleTick = -1;
        private int requestSamples;
        private int updateRequestSamples;
        private String lastRequest = "none";

        private Session(MinecraftServer server) {
            this.server = server;
        }

        private synchronized boolean noteRequest(boolean waiting, boolean insideUpdate, String detail) {
            if (waiting) waits++;
            else syncLoads++;
            if (insideUpdate) requestsInsideUpdates++;
            lastRequest = stamp(detail);
            if (sampleTick != tick) {
                sampleTick = tick;
                requestSamples = 0;
                updateRequestSamples = 0;
            }
            return (insideUpdate ? ++updateRequestSamples : ++requestSamples) <= REQUEST_SAMPLES_PER_TICK;
        }

        private synchronized void recordRequest(boolean insideUpdate, String detail) {
            add(insideUpdate ? anomalies : recent, insideUpdate ? ANOMALY_LIMIT : RECENT_LIMIT, detail);
        }

        private synchronized void recordNested(boolean sameManager, String detail) {
            nestedUpdates++;
            if (sameManager) sameManagerReentries++;
            add(anomalies, ANOMALY_LIMIT, "nested distance update sameManager=" + sameManager + " " + detail);
        }

        private synchronized void recordQueueChange(String operation, String detail) {
            queueChanges++;
            if (queueChanges <= ANOMALY_LIMIT || queueChanges % 128 == 0) {
                add(anomalies, ANOMALY_LIMIT, "holder queue " + operation + " " + detail);
            }
        }

        private void add(Deque<String> entries, int limit, String detail) {
            if (entries.size() == limit) entries.removeFirst();
            entries.addLast(stamp(detail));
        }

        private String stamp(String detail) {
            return "tick=" + tick + " thread=" + Thread.currentThread().getName() + " " + detail;
        }

        private synchronized String report() {
            return "\n\t  Context: tick=" + tick + " players=" + playerCount + " viewDistance=" + viewDistance
                + " simulationDistance=" + simulationDistance + "\n\t  Last reroll: " + lastReroll
                + "\n\t  Last assignment refresh: " + lastRefresh + "\n\t  Last distance update failure: " + lastFailure
                + "\n\t  Last chunk request: " + lastRequest
                + "\n\t  Counts: syncLoads=" + syncLoads + " pendingWaits=" + waits + " requestsInsideUpdates="
                + requestsInsideUpdates + " nestedUpdates=" + nestedUpdates + " sameManagerReentries=" + sameManagerReentries
                + " queueChanges=" + queueChanges + "\n\t  Update anomalies: " + format(anomalies)
                + "\n\t  Recent chunk requests: " + format(recent);
        }

        private static String format(Deque<String> entries) {
            return entries.isEmpty() ? "none" : "\n\t    " + String.join("\n\t    ", entries);
        }
    }
}
