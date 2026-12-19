package com.mmo.server.world;

import com.mmo.server.config.SkillCatalog;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class PlayerEntity {

    private final UUID entityId;
    private final UUID weaponId;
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

    // Cooldowns e progressao por acao (arrays primitivos: zero alocacao no tick)
    private final boolean[] unlockedSkills = new boolean[SkillCatalog.MAX_SKILL_ID + 1];
    private final int[] skillCooldownTicks = new int[SkillCatalog.MAX_SKILL_ID + 1];
    private final List<Short> unlockedSkillOrder = new ArrayList<>();
    private int interactCooldownTicks;

    private int combatLevel = 1;
    private int combatKills = 0;
    private int miningLevel = 1;
    private int miningCount = 0;
    private int oreBalance = 0;
    private int weaponRefineLevel = 0;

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
        this.weaponId = UUID.randomUUID();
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
        unlockSkill(GameWorld.BASIC_ATTACK_SKILL_ID);
    }

    public UUID entityId() {
        return entityId;
    }

    public UUID weaponId() {
        return weaponId;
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

    public boolean hasSkill(short skillId) {
        return skillId >= 0 && skillId < unlockedSkills.length && unlockedSkills[skillId];
    }

    public boolean unlockSkill(short skillId) {
        if (skillId < 0 || skillId >= unlockedSkills.length || unlockedSkills[skillId]) {
            return false;
        }
        unlockedSkills[skillId] = true;
        unlockedSkillOrder.add(skillId);
        return true;
    }

    public int unlockedSkillCount() {
        return unlockedSkillOrder.size();
    }

    public List<Short> unlockedSkillIdsSnapshot() {
        return List.copyOf(unlockedSkillOrder);
    }

    public int skillCooldownTicks(short skillId) {
        if (skillId < 0 || skillId >= skillCooldownTicks.length) {
            return Integer.MAX_VALUE;
        }
        return skillCooldownTicks[skillId];
    }

    public void setSkillCooldownTicks(short skillId, int ticks) {
        if (skillId >= 0 && skillId < skillCooldownTicks.length) {
            skillCooldownTicks[skillId] = Math.max(0, ticks);
        }
    }

    public int interactCooldownTicks() {
        return interactCooldownTicks;
    }

    public void setInteractCooldownTicks(int ticks) {
        this.interactCooldownTicks = Math.max(0, ticks);
    }

    public void decrementCooldowns() {
        for (int i = 0; i < skillCooldownTicks.length; i++) {
            if (skillCooldownTicks[i] > 0) {
                skillCooldownTicks[i]--;
            }
        }
        if (interactCooldownTicks > 0) {
            interactCooldownTicks--;
        }
    }

    public void resetCombatCooldowns() {
        for (int i = 0; i < skillCooldownTicks.length; i++) {
            skillCooldownTicks[i] = 0;
        }
    }

    public int combatLevel() {
        return combatLevel;
    }

    public int combatKills() {
        return combatKills;
    }

    public boolean recordMobKill(int killsPerLevel) {
        this.combatKills++;
        int newLevel = 1 + (this.combatKills / Math.max(1, killsPerLevel));
        if (newLevel > this.combatLevel) {
            this.combatLevel = newLevel;
            this.level = newLevel;
            return true;
        }
        return false;
    }

    public int miningLevel() {
        return miningLevel;
    }

    public int miningCount() {
        return miningCount;
    }

    public boolean recordMining(int oresExtracted, int oresPerLevel) {
        if (oresExtracted <= 0) {
            return false;
        }
        this.miningCount += oresExtracted;
        this.oreBalance += oresExtracted;
        int newLevel = 1 + (this.miningCount / Math.max(1, oresPerLevel));
        if (newLevel > this.miningLevel) {
            this.miningLevel = newLevel;
            return true;
        }
        return false;
    }

    public int oreBalance() {
        return oreBalance;
    }

    public void addOre(int amount) {
        if (amount > 0) {
            this.oreBalance += amount;
        }
    }

    public boolean spendOre(int amount) {
        if (amount <= 0 || this.oreBalance < amount) {
            return false;
        }
        this.oreBalance -= amount;
        return true;
    }

    public int weaponRefineLevel() {
        return weaponRefineLevel;
    }

    public void setWeaponRefineLevel(int weaponRefineLevel) {
        this.weaponRefineLevel = Math.max(0, weaponRefineLevel);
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
