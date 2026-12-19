package com.mmo.server.config;

import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldConfigLoaderTest {

    @Test
    void shouldLoadStarterEntitiesJsonMatchingDesignSpec() throws IOException {
        WorldConfig config = WorldConfigLoader.loadDefault();
        SkillCatalog skills = SkillCatalogLoader.loadDefault();

        assertEquals(3, config.schemaVersion());
        assertEquals("starter_plains", config.world().worldId());
        assertEquals(20, config.world().tickRateHz());
        assertEquals(0.0f, config.world().groundY());

        assertEquals(3.0f, config.economy().miningRange());
        assertEquals(2, config.economy().baseOreYield());
        assertEquals(4, config.worldObjects().size());
        assertEquals(6, skills.skills().size());
        assertEquals(0.0f, skills.awakenChanceOnKill(), 1e-6f);
        assertEquals(0.22f, skills.bossChestSkillChance(), 1e-6f);
        assertFalse(skills.guaranteeFirstAwaken());
        assertEquals("Ira do Ferreiro Lendario", skills.findById((short) 5).displayName());

        assertEquals(EntityType.PLAYER, config.playerDefaults().entityType());
        assertEquals(EntityState.ACTIVE, config.playerDefaults().initialState());
        assertEquals(7.0f, config.playerDefaults().moveSpeed());
        assertEquals(2.6f, config.playerDefaults().attackRange());
        assertEquals(25, config.playerDefaults().attackDamage());
        assertEquals(700, config.playerDefaults().attackCooldownMs());
        assertTrue(config.playerDefaults().sealable());

        WorldConfig.MobTemplateConfig goblin = config.findMobTemplate("goblin_scout");
        assertEquals("Goblin", goblin.displayName());
        assertFalse(goblin.boss());
        assertEquals(EntityType.MONSTER, goblin.entityType());
        assertEquals(EntityState.ACTIVE, goblin.initialState());
        assertEquals(2, goblin.level());
        assertEquals(120, goblin.maxHp());
        assertEquals(3.2f, goblin.moveSpeed());
        assertEquals(4.8f, goblin.chaseSpeed());
        assertEquals(6.0f, goblin.patrolRadius());
        assertEquals(6.0f, goblin.aggroRadius());
        assertEquals(16.0f, goblin.leashRadius());
        assertEquals(20, goblin.respawnSeconds());
        assertFalse(goblin.sealable());

        WorldConfig.MobTemplateConfig boss = config.findMobTemplate("goblin_king_boss");
        assertEquals("Rei Goblin", boss.displayName());
        assertTrue(boss.boss());
        assertEquals(520, boss.maxHp());
        assertFalse(boss.sealable());

        assertEquals(5, config.spawns().size());
        WorldConfig.SpawnConfig spawn = config.spawns().get(0);
        assertEquals("starter_goblin_01", spawn.spawnId());
        assertEquals(UUID.fromString("00000000-0000-4000-8000-000000000101"), spawn.entityId());
        assertEquals(10.0f, spawn.position().x());
        assertEquals(0.0f, spawn.position().y());
        assertEquals(-10.0f, spawn.position().z());
    }
}
