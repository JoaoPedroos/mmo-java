package com.mmo.server.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SkillCatalog(
        int schemaVersion,
        float awakenChanceOnKill,
        float bossChestSkillChance,
        boolean guaranteeFirstAwaken,
        List<SkillDefinition> skills
) {
    public static final int MAX_SKILL_ID = 63;

    public SkillCatalog {
        if (schemaVersion <= 0) {
            throw new IllegalArgumentException("skills.schemaVersion deve ser > 0");
        }
        if (!Float.isFinite(awakenChanceOnKill) || awakenChanceOnKill < 0.0f || awakenChanceOnKill > 1.0f) {
            throw new IllegalArgumentException("awakenChanceOnKill deve estar em [0, 1]");
        }
        if (!Float.isFinite(bossChestSkillChance) || bossChestSkillChance < 0.0f || bossChestSkillChance > 1.0f) {
            throw new IllegalArgumentException("bossChestSkillChance deve estar em [0, 1]");
        }
        skills = skills == null ? List.of() : List.copyOf(skills);
        if (skills.isEmpty()) {
            throw new IllegalArgumentException("Catalogo de skills nao pode estar vazio");
        }
    }

    public SkillDefinition findById(short skillId) {
        for (int i = 0; i < skills.size(); i++) {
            SkillDefinition def = skills.get(i);
            if (def.skillId() == skillId) {
                return def;
            }
        }
        return null;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SkillDefinition(
            short skillId,
            String code,
            String displayName,
            String rarity,
            String unlockSource,
            int awakenWeight,
            float damageMultiplier,
            float range,
            int cooldownMs,
            boolean sealable
    ) {
        public SkillDefinition {
            if (skillId < 0 || skillId > MAX_SKILL_ID) {
                throw new IllegalArgumentException("skillId fora do limite [0.." + MAX_SKILL_ID + "]: " + skillId);
            }
            if (code == null || code.isBlank() || displayName == null || displayName.isBlank()) {
                throw new IllegalArgumentException("skill code e displayName obrigatorios");
            }
            if (rarity == null || rarity.isBlank() || unlockSource == null || unlockSource.isBlank()) {
                throw new IllegalArgumentException("skill rarity e unlockSource obrigatorios");
            }
            if (awakenWeight < 0) {
                throw new IllegalArgumentException("awakenWeight deve ser >= 0");
            }
            if (!Float.isFinite(damageMultiplier) || damageMultiplier <= 0.0f) {
                throw new IllegalArgumentException("damageMultiplier deve ser > 0");
            }
            if (!Float.isFinite(range) || range <= 0.0f) {
                throw new IllegalArgumentException("skill range deve ser > 0");
            }
            if (cooldownMs <= 0) {
                throw new IllegalArgumentException("skill cooldownMs deve ser > 0");
            }
        }
    }
}
