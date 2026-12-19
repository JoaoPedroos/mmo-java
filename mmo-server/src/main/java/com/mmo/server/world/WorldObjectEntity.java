package com.mmo.server.world;

import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;

import java.util.Objects;
import java.util.UUID;

/**
 * Entidade estatica interagivel do mundo (ex: NPC Ferreiro ou Veio de Aco Sombrio).
 */
public final class WorldObjectEntity {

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
}
