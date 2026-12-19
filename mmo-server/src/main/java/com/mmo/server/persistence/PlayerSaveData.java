package com.mmo.server.persistence;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.mmo.shared.model.EntityState;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Snapshot imutavel de personagem persistido no servidor autoritativo.
 * Mantem UUID global do personagem e da arma + EntityState (ACTIVE/SEALED/BANNED)
 * para integracao futura com o modulo mmo-web3 (Seal/Unseal).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PlayerSaveData(
        int schemaVersion,
        UUID entityId,
        UUID weaponId,
        String name,
        EntityState state,
        boolean sealable,
        int combatLevel,
        int combatKills,
        int miningLevel,
        int miningCount,
        int oreBalance,
        int weaponRefineLevel,
        List<Short> unlockedSkillIds
) {
    public static final int CURRENT_SCHEMA_VERSION = 1;

    public PlayerSaveData {
        if (schemaVersion <= 0) {
            schemaVersion = CURRENT_SCHEMA_VERSION;
        }
        Objects.requireNonNull(entityId, "entityId");
        Objects.requireNonNull(weaponId, "weaponId");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name obrigatorio em PlayerSaveData");
        }
        if (state == null) {
            state = EntityState.ACTIVE;
        }
        combatLevel = Math.max(1, combatLevel);
        combatKills = Math.max(0, combatKills);
        miningLevel = Math.max(1, miningLevel);
        miningCount = Math.max(0, miningCount);
        oreBalance = Math.max(0, oreBalance);
        weaponRefineLevel = Math.max(0, weaponRefineLevel);
        unlockedSkillIds = (unlockedSkillIds == null || unlockedSkillIds.isEmpty())
                ? List.of((short) 0)
                : List.copyOf(unlockedSkillIds);
    }
}
