package com.mmo.server.world;

import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;

import java.util.Objects;
import java.util.UUID;

public final class PlayerEntity {

    private final UUID entityId;
    private final String name;
    private final SessionSender sender;
    private final boolean sealable;
    private final int maxHp;

    private EntityState state;
    private int level;
    private int hp;

    private float x;
    private float y;
    private float z;
    private float yaw;

    private boolean hasPendingMove;
    private float pendingTargetX;
    private float pendingTargetZ;
    private int attackCooldownTicks;

    public PlayerEntity(
            UUID entityId,
            String name,
            SessionSender sender,
            EntityState initialState,
            int level,
            int maxHp,
            boolean sealable,
            float spawnX,
            float spawnY,
            float spawnZ,
            float spawnYaw
    ) {
        this.entityId = Objects.requireNonNull(entityId, "entityId");
        this.name = Objects.requireNonNull(name, "name");
        this.sender = Objects.requireNonNull(sender, "sender");
        this.state = Objects.requireNonNull(initialState, "initialState");
        this.level = level;
        this.maxHp = maxHp;
        this.hp = maxHp;
        this.sealable = sealable;
        this.x = spawnX;
        this.y = spawnY;
        this.z = spawnZ;
        this.yaw = spawnYaw;
    }

    public UUID entityId() {
        return entityId;
    }

    public EntityType entityType() {
        return EntityType.PLAYER;
    }

    public String name() {
        return name;
    }

    public SessionSender sender() {
        return sender;
    }

    public EntityState state() {
        return state;
    }

    public void setState(EntityState state) {
        this.state = Objects.requireNonNull(state, "state");
        if (state != EntityState.ACTIVE) {
            this.hasPendingMove = false;
        }
    }

    public boolean isActive() {
        return state == EntityState.ACTIVE;
    }

    public boolean sealable() {
        return sealable;
    }

    public int level() {
        return level;
    }

    public int hp() {
        return hp;
    }

    public int maxHp() {
        return maxHp;
    }

    public boolean isAlive() {
        return hp > 0;
    }

    public void setHp(int hp) {
        this.hp = Math.max(0, Math.min(maxHp, hp));
    }

    public void restoreFullHp() {
        this.hp = maxHp;
    }

    public int attackCooldownTicks() {
        return attackCooldownTicks;
    }

    public void setAttackCooldownTicks(int ticks) {
        this.attackCooldownTicks = Math.max(0, ticks);
    }

    public void decrementAttackCooldown() {
        if (attackCooldownTicks > 0) {
            attackCooldownTicks--;
        }
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public float z() {
        return z;
    }

    public float yaw() {
        return yaw;
    }

    public void setPosition(float x, float y, float z, float yaw) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
    }

    public void setYaw(float yaw) {
        this.yaw = yaw;
    }

    public void setPendingMoveTarget(float targetX, float targetZ) {
        this.pendingTargetX = targetX;
        this.pendingTargetZ = targetZ;
        this.hasPendingMove = true;
    }

    public boolean hasPendingMove() {
        return hasPendingMove;
    }

    public float pendingTargetX() {
        return pendingTargetX;
    }

    public float pendingTargetZ() {
        return pendingTargetZ;
    }

    public void clearPendingMove() {
        this.hasPendingMove = false;
    }
}
