package com.mmo.server.world;

import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;

import java.util.Objects;
import java.util.UUID;

/**
 * Entidade interagivel do mundo (ex: NPC Ferreiro, Veio de Aco Sombrio ou Bau de World Boss).
 * Objetos permanentes possuem lifetimeTicks = -1; baus dinamicos expiram automaticamente.
 */
public final class WorldObjectEntity {

    public static final int PERMANENT_LIFETIME = -1;

    private final UUID entityId;
    private final String objectId;
    private final EntityType entityType;
    private final String displayName;
    private final String role;
    private final boolean sealable;
    private final float x;
    private final float y;
    private final float z;
    private final float yaw;
    private final EntityState state;
    private int remainingLifetimeTicks;

    public WorldObjectEntity(
            UUID entityId,
            String objectId,
            EntityType entityType,
            String displayName,
            String role,
            boolean sealable,
            float x,
            float y,
            float z,
            float yaw
    ) {
        this(entityId, objectId, entityType, displayName, role, sealable, x, y, z, yaw, PERMANENT_LIFETIME);
    }

    public WorldObjectEntity(
            UUID entityId,
            String objectId,
            EntityType entityType,
            String displayName,
            String role,
            boolean sealable,
            float x,
            float y,
            float z,
            float yaw,
            int lifetimeTicks
    ) {
        this.entityId = Objects.requireNonNull(entityId, "entityId");
        this.objectId = Objects.requireNonNull(objectId, "objectId");
        this.entityType = Objects.requireNonNull(entityType, "entityType");
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        this.role = Objects.requireNonNull(role, "role");
        this.sealable = sealable;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.state = EntityState.ACTIVE;
        this.remainingLifetimeTicks = lifetimeTicks;
    }

    public UUID entityId() {
        return entityId;
    }

    public String objectId() {
        return objectId;
    }

    public EntityType entityType() {
        return entityType;
    }

    public String displayName() {
        return displayName;
    }

    public String role() {
        return role;
    }

    public boolean sealable() {
        return sealable;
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

    public EntityState state() {
        return state;
    }

    public boolean isActive() {
        return state == EntityState.ACTIVE;
    }

    public boolean isTemporary() {
        return remainingLifetimeTicks >= 0;
    }

    public int remainingLifetimeTicks() {
        return remainingLifetimeTicks;
    }

    /**
     * Decrementa o tempo de vida de objetos temporarios (como Baus de World Boss).
     * Retorna true se o objeto expirou neste tick e deve ser removido do mundo.
     */
    public boolean tickLifetimeExpired() {
        if (remainingLifetimeTicks < 0) {
            return false;
        }
        remainingLifetimeTicks--;
        return remainingLifetimeTicks <= 0;
    }
}
