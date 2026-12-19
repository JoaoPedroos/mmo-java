package com.mmo.server.world;

import com.mmo.server.config.WorldConfig.MobTemplateConfig;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;

import java.util.Objects;
import java.util.UUID;

public final class MobEntity {

    private final UUID entityId;
    private final String spawnId;
    private final MobTemplateConfig template;
    private final float spawnX;
    private final float spawnY;
    private final float spawnZ;
    private final float spawnYaw;

    private EntityState state;
    private MobAiState aiState;
    private int hp;

    private float x;
    private float y;
    private float z;
    private float yaw;

    private float waypointX;
    private float waypointZ;

    private int idleTicksRemaining;
    private int attackCooldownTicks;
    private int respawnTicksRemaining;
    private UUID targetPlayerId;

    public MobEntity(
            UUID entityId,
            String spawnId,
            MobTemplateConfig template,
            float spawnX,
            float spawnY,
            float spawnZ,
            float spawnYaw,
            int initialIdleTicks
    ) {
        this.entityId = Objects.requireNonNull(entityId, "entityId");
        this.spawnId = Objects.requireNonNull(spawnId, "spawnId");
        this.template = Objects.requireNonNull(template, "template");
        this.spawnX = spawnX;
        this.spawnY = spawnY;
        this.spawnZ = spawnZ;
        this.spawnYaw = spawnYaw;

        this.state = template.initialState();
        this.aiState = MobAiState.IDLE;
        this.hp = template.maxHp();
        this.x = spawnX;
        this.y = spawnY;
        this.z = spawnZ;
        this.yaw = spawnYaw;
        this.waypointX = spawnX;
        this.waypointZ = spawnZ;
        this.idleTicksRemaining = Math.max(0, initialIdleTicks);
    }

    public UUID entityId() {
        return entityId;
    }

    public String spawnId() {
        return spawnId;
    }

    public MobTemplateConfig template() {
        return template;
    }

    public EntityType entityType() {
        return template.entityType();
    }

    public String name() {
        return template.displayName();
    }

    public boolean sealable() {
        return template.sealable();
    }

    public boolean isBoss() {
        return template.boss();
    }

    public EntityState state() {
        return state;
    }

    public void setState(EntityState state) {
        this.state = Objects.requireNonNull(state, "state");
    }

    public boolean isActive() {
        return state == EntityState.ACTIVE;
    }

    public MobAiState aiState() {
        return aiState;
    }

    public void setAiState(MobAiState aiState) {
        this.aiState = Objects.requireNonNull(aiState, "aiState");
    }

    public int hp() {
        return hp;
    }

    public int maxHp() {
        return template.maxHp();
    }

    public void setHp(int hp) {
        this.hp = Math.max(0, Math.min(template.maxHp(), hp));
    }

    public void restoreFullHp() {
        this.hp = template.maxHp();
    }

    public float spawnX() {
        return spawnX;
    }

    public float spawnY() {
        return spawnY;
    }

    public float spawnZ() {
        return spawnZ;
    }

    public float spawnYaw() {
        return spawnYaw;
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

    public float waypointX() {
        return waypointX;
    }

    public float waypointZ() {
        return waypointZ;
    }

    public void setWaypoint(float waypointX, float waypointZ) {
        this.waypointX = waypointX;
        this.waypointZ = waypointZ;
    }

    public int idleTicksRemaining() {
        return idleTicksRemaining;
    }

    public void setIdleTicksRemaining(int idleTicksRemaining) {
        this.idleTicksRemaining = Math.max(0, idleTicksRemaining);
    }

    public int decrementIdleTicks() {
        if (idleTicksRemaining > 0) {
            idleTicksRemaining--;
        }
        return idleTicksRemaining;
    }

    public int attackCooldownTicks() {
        return attackCooldownTicks;
    }

    public void setAttackCooldownTicks(int attackCooldownTicks) {
        this.attackCooldownTicks = Math.max(0, attackCooldownTicks);
    }

    public void decrementAttackCooldown() {
        if (attackCooldownTicks > 0) {
            attackCooldownTicks--;
        }
    }

    public int respawnTicksRemaining() {
        return respawnTicksRemaining;
    }

    public void setRespawnTicksRemaining(int respawnTicksRemaining) {
        this.respawnTicksRemaining = Math.max(0, respawnTicksRemaining);
    }

    public int decrementRespawnTicks() {
        if (respawnTicksRemaining > 0) {
            respawnTicksRemaining--;
        }
        return respawnTicksRemaining;
    }

    public UUID targetPlayerId() {
        return targetPlayerId;
    }

    public void setTargetPlayerId(UUID targetPlayerId) {
        this.targetPlayerId = targetPlayerId;
    }

    public void clearTarget() {
        this.targetPlayerId = null;
    }

    public float distanceSquaredToSpawn() {
        float dx = x - spawnX;
        float dz = z - spawnZ;
        return (dx * dx) + (dz * dz);
    }
}
