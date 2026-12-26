package com.mmo.server.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@JsonIgnoreProperties(ignoreUnknown = true)
public record WorldConfig(
        int schemaVersion,
        WorldSettings world,
        EconomyConfig economy,
        PlayerDefaults playerDefaults,
        List<MobTemplateConfig> mobTemplates,
        List<SpawnConfig> spawns,
        List<WorldObjectConfig> worldObjects
) {
    public WorldConfig {
        if (schemaVersion <= 0) {
            throw new IllegalArgumentException("schemaVersion deve ser > 0");
        }
        if (world == null) {
            throw new IllegalArgumentException("world obrigatorio");
        }
        if (economy == null) {
            economy = EconomyConfig.defaults();
        }
        if (playerDefaults == null) {
            throw new IllegalArgumentException("playerDefaults obrigatorio");
        }
        mobTemplates = mobTemplates == null ? List.of() : List.copyOf(mobTemplates);
        spawns = spawns == null ? List.of() : List.copyOf(spawns);
        worldObjects = worldObjects == null ? List.of() : List.copyOf(worldObjects);

        Map<String, MobTemplateConfig> byId = mobTemplates.stream()
                .collect(Collectors.toMap(MobTemplateConfig::templateId, Function.identity()));
        for (SpawnConfig spawn : spawns) {
            if (!byId.containsKey(spawn.templateId())) {
                throw new IllegalArgumentException("Spawn referencia templateId inexistente: " + spawn.templateId());
            }
        }
    }

    public MobTemplateConfig findMobTemplate(String templateId) {
        for (int i = 0; i < mobTemplates.size(); i++) {
            MobTemplateConfig template = mobTemplates.get(i);
            if (template.templateId().equals(templateId)) {
                return template;
            }
        }
        throw new IllegalArgumentException("MobTemplate nao encontrado: " + templateId);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record WorldSettings(
            String worldId,
            int tickRateHz,
            float groundY,
            WorldBounds bounds
    ) {
        public WorldSettings {
            if (worldId == null || worldId.isBlank()) {
                throw new IllegalArgumentException("worldId obrigatorio");
            }
            if (tickRateHz <= 0 || tickRateHz > 120) {
                throw new IllegalArgumentException("tickRateHz fora do intervalo permitido: " + tickRateHz);
            }
            requireFinite("groundY", groundY);
            if (bounds == null) {
                throw new IllegalArgumentException("bounds obrigatorio");
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record WorldBounds(float minX, float maxX, float minZ, float maxZ) {
        public WorldBounds {
            requireFinite("minX", minX);
            requireFinite("maxX", maxX);
            requireFinite("minZ", minZ);
            requireFinite("maxZ", maxZ);
            if (minX >= maxX || minZ >= maxZ) {
                throw new IllegalArgumentException("Limites de mundo invalidos");
            }
        }

        public float clampX(float x) {
            return Math.max(minX, Math.min(maxX, x));
        }

        public float clampZ(float z) {
            return Math.max(minZ, Math.min(maxZ, z));
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PositionConfig(float x, float y, float z, float yaw) {
        public PositionConfig {
            requireFinite("x", x);
            requireFinite("y", y);
            requireFinite("z", z);
            requireFinite("yaw", yaw);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PlayerDefaults(
            EntityType entityType,
            EntityState initialState,
            int level,
            int maxHp,
            float moveSpeed,
            float maxAllowedSpeedMultiplier,
            float attackRange,
            int attackDamage,
            int attackCooldownMs,
            PositionConfig spawnPoint,
            boolean sealable,
            Integer defense,
            Integer accuracy,
            Integer evasion,
            Float critRate
    ) {
        public PlayerDefaults {
            if (entityType != EntityType.PLAYER) {
                throw new IllegalArgumentException("playerDefaults.entityType deve ser PLAYER");
            }
            if (initialState == null) {
                throw new IllegalArgumentException("playerDefaults.initialState obrigatorio");
            }
            if (level <= 0 || maxHp <= 0) {
                throw new IllegalArgumentException("playerDefaults.level e maxHp devem ser > 0");
            }
            requirePositiveFinite("moveSpeed", moveSpeed);
            if (!Float.isFinite(maxAllowedSpeedMultiplier) || maxAllowedSpeedMultiplier < 1.0f) {
                throw new IllegalArgumentException("maxAllowedSpeedMultiplier deve ser >= 1.0");
            }
            requirePositiveFinite("attackRange", attackRange);
            if (attackDamage <= 0 || attackCooldownMs <= 0) {
                throw new IllegalArgumentException("playerDefaults.attackDamage e attackCooldownMs devem ser > 0");
            }
            if (spawnPoint == null) {
                throw new IllegalArgumentException("playerDefaults.spawnPoint obrigatorio");
            }
            defense = defense == null ? 0 : Math.max(0, defense);
            accuracy = accuracy == null ? 1050 : Math.max(0, accuracy);
            evasion = evasion == null ? 650 : Math.max(0, evasion);
            critRate = critRate == null ? 0.08f : Math.max(0.0f, Math.min(1.0f, critRate));
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MobTemplateConfig(
            String templateId,
            String displayName,
            EntityType entityType,
            EntityState initialState,
            boolean boss,
            int level,
            int maxHp,
            float moveSpeed,
            float chaseSpeed,
            float returnSpeed,
            float patrolRadius,
            int patrolPauseMinMs,
            int patrolPauseMaxMs,
            float waypointTolerance,
            float aggroRadius,
            float leashRadius,
            float attackRange,
            int attackDamage,
            int attackCooldownMs,
            int respawnSeconds,
            boolean sealable,
            Integer defense,
            Integer accuracy,
            Integer evasion,
            Float critRate
    ) {
        public MobTemplateConfig {
            if (templateId == null || templateId.isBlank()) {
                throw new IllegalArgumentException("templateId obrigatorio");
            }
            if (displayName == null || displayName.isBlank()) {
                throw new IllegalArgumentException("displayName obrigatorio");
            }
            if (entityType == null || initialState == null) {
                throw new IllegalArgumentException("entityType e initialState obrigatorios");
            }
            if (level <= 0 || maxHp <= 0) {
                throw new IllegalArgumentException("level e maxHp devem ser > 0");
            }
            requirePositiveFinite("moveSpeed", moveSpeed);
            requirePositiveFinite("chaseSpeed", chaseSpeed);
            requirePositiveFinite("returnSpeed", returnSpeed);
            requireNonNegativeFinite("patrolRadius", patrolRadius);
            if (patrolPauseMinMs < 0 || patrolPauseMaxMs < patrolPauseMinMs) {
                throw new IllegalArgumentException("Intervalo de patrolPause invalido");
            }
            requirePositiveFinite("waypointTolerance", waypointTolerance);
            requireNonNegativeFinite("aggroRadius", aggroRadius);
            requirePositiveFinite("leashRadius", leashRadius);
            requirePositiveFinite("attackRange", attackRange);
            if (attackDamage < 0 || attackCooldownMs <= 0 || respawnSeconds <= 0) {
                throw new IllegalArgumentException("Parametros de combate/respawn invalidos");
            }
            defense = defense == null ? (boss ? 20 : 0) : Math.max(0, defense);
            accuracy = accuracy == null ? (boss ? 1350 : 1050) : Math.max(0, accuracy);
            evasion = evasion == null ? (boss ? 1150 : 600) : Math.max(0, evasion);
            critRate = critRate == null ? (boss ? 0.14f : 0.05f) : Math.max(0.0f, Math.min(1.0f, critRate));
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SpawnConfig(
            String spawnId,
            UUID entityId,
            String templateId,
            PositionConfig position
    ) {
        public SpawnConfig {
            if (spawnId == null || spawnId.isBlank()) {
                throw new IllegalArgumentException("spawnId obrigatorio");
            }
            if (entityId == null) {
                throw new IllegalArgumentException("spawn.entityId obrigatorio");
            }
            if (templateId == null || templateId.isBlank()) {
                throw new IllegalArgumentException("spawn.templateId obrigatorio");
            }
            if (position == null) {
                throw new IllegalArgumentException("spawn.position obrigatorio");
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EconomyConfig(
            float miningRange,
            int miningCooldownMs,
            int baseOreYield,
            int oresPerMiningLevel,
            int killsPerCombatLevel,
            int oreDropOnMobKill,
            float blacksmithInteractRange,
            int refineCooldownMs,
            int refineBaseOreCost,
            int refineOreCostPerLevel,
            int minMarketSellLevel
    ) {
        public EconomyConfig {
            requirePositiveFinite("miningRange", miningRange);
            requirePositiveFinite("blacksmithInteractRange", blacksmithInteractRange);
            if (miningCooldownMs <= 0 || baseOreYield <= 0 || oresPerMiningLevel <= 0
                    || killsPerCombatLevel <= 0 || oreDropOnMobKill < 0
                    || refineCooldownMs <= 0 || refineBaseOreCost <= 0 || refineOreCostPerLevel < 0) {
                throw new IllegalArgumentException("Parametros de economia invalidos");
            }
            if (minMarketSellLevel <= 0) {
                minMarketSellLevel = 2;
            }
        }

        public static EconomyConfig defaults() {
            return new EconomyConfig(3.0f, 1200, 2, 6, 2, 1, 3.2f, 800, 3, 2, 2);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record WorldObjectConfig(
            String objectId,
            UUID entityId,
            EntityType entityType,
            String displayName,
            String role,
            boolean sealable,
            PositionConfig position
    ) {
        public WorldObjectConfig {
            if (objectId == null || objectId.isBlank() || displayName == null || displayName.isBlank()
                    || role == null || role.isBlank()) {
                throw new IllegalArgumentException("Campos de texto de WorldObjectConfig obrigatorios");
            }
            if (entityId == null || entityType == null || position == null) {
                throw new IllegalArgumentException("entityId, entityType e position de WorldObjectConfig obrigatorios");
            }
        }
    }

    private static void requireFinite(String field, float value) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(field + " deve ser finito");
        }
    }

    private static void requirePositiveFinite(String field, float value) {
        if (!Float.isFinite(value) || value <= 0.0f) {
            throw new IllegalArgumentException(field + " deve ser > 0 e finito");
        }
    }

    private static void requireNonNegativeFinite(String field, float value) {
        if (!Float.isFinite(value) || value < 0.0f) {
            throw new IllegalArgumentException(field + " deve ser >= 0 e finito");
        }
    }
}
