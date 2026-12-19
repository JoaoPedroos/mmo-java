package com.mmo.client.world;

import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;

import java.util.Objects;
import java.util.UUID;

/**
 * Representacao puramente visual de uma entidade recebida do servidor.
 * Nao possui nenhuma logica autoritativa (sem IA, HP ou validacao de movimento).
 */
public final class VisualEntity {

    public static final float INTERPOLATION_RATE = 14.0f;
    public static final float TELEPORT_SNAP_DISTANCE_SQ = 100.0f; // 10 unidades
    private static final float SNAP_EPSILON_SQ = 1e-6f;
    private static final float PI = (float) Math.PI;
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private final UUID entityId;
    private final EntityType entityType;
    private final boolean localPlayer;

    private String name;
    private EntityState state;

    private float renderX;
    private float renderY;
    private float renderZ;
    private float renderYaw;

    private float targetX;
    private float targetY;
    private float targetZ;
    private float targetYaw;

    private float walkPhase;
    private float walkBlend;

    private boolean hasVitals;
    private int currentHp;
    private int maxHp;
    private float attackSwingTimer;
    private float hitFlashTimer;

    private static final float ATTACK_SWING_DURATION = 0.22f;
    private static final float HIT_FLASH_DURATION = 0.20f;

    public VisualEntity(
            UUID entityId,
            EntityType entityType,
            String name,
            EntityState state,
            boolean localPlayer,
            float x,
            float y,
            float z,
            float yaw
    ) {
        this.entityId = Objects.requireNonNull(entityId, "entityId");
        this.entityType = Objects.requireNonNull(entityType, "entityType");
        this.name = Objects.requireNonNull(name, "name");
        this.state = Objects.requireNonNull(state, "state");
        this.localPlayer = localPlayer;
        snapTo(x, y, z, yaw);
    }

    public void updateMetadata(String name, EntityState state) {
        this.name = Objects.requireNonNull(name, "name");
        this.state = Objects.requireNonNull(state, "state");
    }

    public void applyVitals(int currentHp, int maxHp) {
        if (maxHp <= 0) {
            return;
        }
        this.maxHp = maxHp;
        this.currentHp = Math.max(0, Math.min(maxHp, currentHp));
        this.hasVitals = true;
    }

    public void applyRemainingHp(int remainingHp) {
        if (!hasVitals) {
            return;
        }
        this.currentHp = Math.max(0, Math.min(maxHp, remainingHp));
    }

    public void triggerAttackSwing() {
        this.attackSwingTimer = ATTACK_SWING_DURATION;
    }

    public void triggerHitFlash() {
        this.hitFlashTimer = HIT_FLASH_DURATION;
    }

    public void snapTo(float x, float y, float z, float yaw) {
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z) || !Float.isFinite(yaw)) {
            return;
        }
        this.renderX = x;
        this.renderY = y;
        this.renderZ = z;
        this.renderYaw = yaw;
        this.targetX = x;
        this.targetY = y;
        this.targetZ = z;
        this.targetYaw = yaw;
        this.walkBlend = 0.0f;
    }

    public void applyAuthoritativeTarget(float x, float y, float z, float yaw) {
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z) || !Float.isFinite(yaw)) {
            return;
        }
        float dx = x - renderX;
        float dy = y - renderY;
        float dz = z - renderZ;
        float distSq = (dx * dx) + (dy * dy) + (dz * dz);

        if (distSq >= TELEPORT_SNAP_DISTANCE_SQ) {
            snapTo(x, y, z, yaw);
            return;
        }

        this.targetX = x;
        this.targetY = y;
        this.targetZ = z;
        this.targetYaw = yaw;
    }

    public void interpolate(float deltaTime) {
        if (!Float.isFinite(deltaTime) || deltaTime <= 0.0f) {
            return;
        }

        float prevX = renderX;
        float prevZ = renderZ;

        float alpha = 1.0f - (float) Math.exp(-INTERPOLATION_RATE * deltaTime);
        if (alpha > 1.0f) {
            alpha = 1.0f;
        }

        float dx = targetX - renderX;
        float dy = targetY - renderY;
        float dz = targetZ - renderZ;
        float distSq = (dx * dx) + (dy * dy) + (dz * dz);

        if (distSq <= SNAP_EPSILON_SQ) {
            renderX = targetX;
            renderY = targetY;
            renderZ = targetZ;
        } else {
            renderX += dx * alpha;
            renderY += dy * alpha;
            renderZ += dz * alpha;
        }

        float yawDiff = wrapAngleDiff(targetYaw - renderYaw);
        if (Math.abs(yawDiff) <= 1e-4f) {
            renderYaw = targetYaw;
        } else {
            renderYaw = normalizeAngle(renderYaw + (yawDiff * alpha));
        }

        // Animacao puramente visual (arcade bobbing) baseada na velocidade interpolada
        float movedHoriz = (float) Math.hypot(renderX - prevX, renderZ - prevZ);
        float speed = movedHoriz / deltaTime;
        float targetBlend = Math.min(1.0f, speed / 2.0f);
        walkBlend += (targetBlend - walkBlend) * Math.min(1.0f, deltaTime * 12.0f);
        if (walkBlend > 0.02f) {
            walkPhase = (walkPhase + (deltaTime * 11.0f)) % TWO_PI;
        } else {
            walkBlend = 0.0f;
            walkPhase = 0.0f;
        }

        if (attackSwingTimer > 0.0f) {
            attackSwingTimer = Math.max(0.0f, attackSwingTimer - deltaTime);
        }
        if (hitFlashTimer > 0.0f) {
            hitFlashTimer = Math.max(0.0f, hitFlashTimer - deltaTime);
        }
    }

    public float walkBobY() {
        return Math.abs((float) Math.sin(walkPhase)) * 0.11f * walkBlend;
    }

    public float walkTiltZ() {
        return (float) Math.sin(walkPhase) * 0.07f * walkBlend;
    }

    public float walkBlend() {
        return walkBlend;
    }

    public boolean hasVitals() {
        return hasVitals;
    }

    public int currentHp() {
        return currentHp;
    }

    public int maxHp() {
        return maxHp;
    }

    public float hpRatio() {
        if (!hasVitals || maxHp <= 0) {
            return 1.0f;
        }
        return (float) currentHp / (float) maxHp;
    }

    public float attackLungePitch() {
        if (attackSwingTimer <= 0.0f) {
            return 0.0f;
        }
        float progress = 1.0f - (attackSwingTimer / ATTACK_SWING_DURATION);
        return (float) Math.sin(progress * Math.PI) * 0.28f;
    }

    public float hitPopY() {
        if (hitFlashTimer <= 0.0f) {
            return 0.0f;
        }
        float progress = 1.0f - (hitFlashTimer / HIT_FLASH_DURATION);
        return (float) Math.sin(progress * Math.PI) * 0.18f;
    }

    public boolean isHitFlashing() {
        return hitFlashTimer > 0.0f;
    }

    public boolean isAttackSwinging() {
        return attackSwingTimer > 0.0f;
    }

    private static float wrapAngleDiff(float diff) {
        float wrapped = diff % TWO_PI;
        if (wrapped > PI) {
            wrapped -= TWO_PI;
        } else if (wrapped < -PI) {
            wrapped += TWO_PI;
        }
        return wrapped;
    }

    private static float normalizeAngle(float angle) {
        float normalized = angle % TWO_PI;
        if (normalized > PI) {
            normalized -= TWO_PI;
        } else if (normalized < -PI) {
            normalized += TWO_PI;
        }
        return normalized;
    }

    public UUID entityId() {
        return entityId;
    }

    public EntityType entityType() {
        return entityType;
    }

    public String name() {
        return name;
    }

    public EntityState state() {
        return state;
    }

    public boolean isLocalPlayer() {
        return localPlayer;
    }

    public boolean isBoss() {
        return entityType == EntityType.MONSTER
                && (maxHp >= 400 || name.contains("Rei") || name.contains("Boss"));
    }

    public boolean isBossChest() {
        return entityType == EntityType.RESOURCE_NODE
                && (name.startsWith("Bau") || name.contains("Boss"));
    }

    public float renderX() {
        return renderX;
    }

    public float renderY() {
        return renderY;
    }

    public float renderZ() {
        return renderZ;
    }

    public float renderYaw() {
        return renderYaw;
    }

    public float targetX() {
        return targetX;
    }

    public float targetY() {
        return targetY;
    }

    public float targetZ() {
        return targetZ;
    }

    public float targetYaw() {
        return targetYaw;
    }
}
