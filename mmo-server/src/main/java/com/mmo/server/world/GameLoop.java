package com.mmo.server.world;

import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Executa {@link GameWorld#tick()} em uma unica thread dedicada com passo fixo
 * (padrao: 20 ticks/s = 50 ms por tick).
 */
public final class GameLoop implements AutoCloseable {

    private final GameWorld world;
    private final long tickIntervalNanos;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final ScheduledExecutorService executor;
    private ScheduledFuture<?> task;

    public GameLoop(GameWorld world) {
        this.world = Objects.requireNonNull(world, "world");
        this.tickIntervalNanos = TimeUnit.SECONDS.toNanos(1) / world.tickRateHz();
        this.executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "mmo-world-tick");
            thread.setDaemon(false);
            return thread;
        });
    }

    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        this.task = executor.scheduleAtFixedRate(
                this::safeTick,
                0L,
                tickIntervalNanos,
                TimeUnit.NANOSECONDS
        );
    }

    private void safeTick() {
        try {
            world.tick();
        } catch (Throwable t) {
            System.err.println("[mmo-server] Erro inesperado no tick " + world.currentTick() + ": " + t.getMessage());
        }
    }

    public boolean isRunning() {
        return running.get();
    }

    @Override
    public void close() {
        running.set(false);
        if (task != null) {
            task.cancel(false);
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(3, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
