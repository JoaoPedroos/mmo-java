package com.mmo.server.persistence;

import com.mmo.server.config.SkillCatalog;
import com.mmo.server.config.SkillCatalogLoader;
import com.mmo.server.config.WorldConfig;
import com.mmo.server.config.WorldConfigLoader;
import com.mmo.server.world.GameWorld;
import com.mmo.server.world.MobEntity;
import com.mmo.server.world.PlayerEntity;
import com.mmo.server.world.ServerCommand;
import com.mmo.server.world.SessionSender;
import com.mmo.server.world.WorldObjectEntity;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.protocol.Packet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes da Sprint 9: persistencia assincrona atomica de personagens (UUID/EntityState/Skills/Refino),
 * bloqueio de personagem SEALED salvo, Pocao de Cura [Q], e regeneracao na Vila Segura vs campo.
 */
class PlayerPersistenceAndRegenTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldPersistAndRestorePlayerAcrossServerRestartsPreservingGlobalUuids() throws Exception {
        WorldConfig config = WorldConfigLoader.loadDefault();
        SkillCatalog defaultSkills = SkillCatalogLoader.loadDefault();
        SkillCatalog luckySkills = new SkillCatalog(
                defaultSkills.schemaVersion(), 0.0f, 1.0f, false, defaultSkills.skills()
        );

        UUID originalPlayerId;
        UUID originalWeaponId;
        short unlockedSkillId;

        try (JsonPlayerRepository repo = new JsonPlayerRepository(tempDir)) {
            GameWorld world1 = new GameWorld(config, luckySkills, new Random(11L), repo);
            UUID session1 = UUID.randomUUID();
            RecordingSender sender1 = new RecordingSender();

            world1.enqueue(new ServerCommand.Login(session1, null, 1, "Joao", EntityState.ACTIVE, sender1));
            world1.tick();

            PlayerEntity p1 = world1.findPlayerBySession(session1);
            assertNotNull(p1);
            originalPlayerId = p1.entityId();
            originalWeaponId = p1.weaponId();

            // Minera Aco Sombrio (+2) e refina arma +1 (usando 3 de Aco apos abater o World Boss)
            UUID oreId = UUID.fromString("00000000-0000-4000-8000-000000000301");
            WorldObjectEntity ore = world1.findWorldObjectById(oreId);
            p1.setPosition(ore.x() + 1.0f, 0.0f, ore.z(), 0.0f);
            world1.enqueue(new ServerCommand.Interact(session1, oreId));
            world1.tick();
            assertEquals(2, p1.oreBalance());

            // Derrota World Boss e abre Bau para despertar skill e subir nivel de combate (+20 HP max)
            UUID bossId = UUID.fromString("00000000-0000-4000-8000-000000000199");
            MobEntity boss = world1.findMobById(bossId);
            boss.setHp(10);
            p1.setPosition(boss.x(), 0.0f, boss.z() + 1.5f, 0.0f);
            world1.enqueue(new ServerCommand.Attack(session1, bossId, (short) 0));
            world1.tick();

            for (int w = 0; w < 25; w++) {
                world1.tick();
            }
            WorldObjectEntity chest = world1.findWorldObjectsByRole(GameWorld.ROLE_BOSS_CHEST).get(0);
            world1.enqueue(new ServerCommand.Interact(session1, chest.entityId()));
            world1.tick();

            assertEquals(2, p1.unlockedSkillCount());
            unlockedSkillId = p1.unlockedSkillIdsSnapshot().get(1);

            // Mata mais 1 Goblin para subir Maestria de Combate para Nv.2 (maxHp 200 -> 220)
            UUID goblinId = UUID.fromString("00000000-0000-4000-8000-000000000101");
            MobEntity goblin = world1.findMobById(goblinId);
            goblin.setHp(10);
            p1.setPosition(goblin.x(), 0.0f, goblin.z() + 1.5f, 0.0f);
            world1.enqueue(new ServerCommand.Attack(session1, goblinId, (short) 0));
            world1.tick();
            assertEquals(2, p1.combatLevel());
            assertEquals(220, p1.maxHp());

            // Refina arma para +1 no Ferreiro
            for (int w = 0; w < 25; w++) {
                world1.tick();
            }
            UUID smithId = UUID.fromString("00000000-0000-4000-8000-000000000201");
            WorldObjectEntity smith = world1.findWorldObjectById(smithId);
            p1.setPosition(smith.x() + 1.2f, 0.0f, smith.z(), 0.0f);
            world1.enqueue(new ServerCommand.Interact(session1, smithId));
            world1.tick();
            assertEquals(1, p1.weaponRefineLevel());

            int savedOre = p1.oreBalance();
            world1.enqueue(new ServerCommand.Disconnect(session1));
            world1.tick();
            repo.awaitPendingSaves();

            // Simula reinicio completo do servidor em um novo GameWorld apontando para o mesmo diretorio
            GameWorld world2 = new GameWorld(config, luckySkills, new Random(22L), repo);
            UUID session2 = UUID.randomUUID();
            RecordingSender sender2 = new RecordingSender();
            world2.enqueue(new ServerCommand.Login(session2, null, 1, "Joao", EntityState.ACTIVE, sender2));
            world2.tick();

            PlayerEntity restored = world2.findPlayerBySession(session2);
            assertNotNull(restored);
            assertEquals(originalPlayerId, restored.entityId(), "UUID global do personagem deve persistir");
            assertEquals(originalWeaponId, restored.weaponId(), "UUID global da arma deve persistir");
            assertEquals(2, restored.combatLevel());
            assertEquals(220, restored.maxHp());
            assertEquals(1, restored.weaponRefineLevel());
            assertEquals(savedOre, restored.oreBalance());
            assertTrue(restored.hasSkill(unlockedSkillId), "Skill despertada deve ser restaurada");
            assertTrue(sender2.sent.stream().anyMatch(p ->
                    p instanceof Packet.ChatMessage c && c.message().contains("[SAVE]")));
        }
    }

    @Test
    void shouldBlockSealedPersistedCharacterAndSanitizePathTraversalNames() throws Exception {
        WorldConfig config = WorldConfigLoader.loadDefault();
        SkillCatalog skills = SkillCatalogLoader.loadDefault();

        assertEquals("etcpasswd", JsonPlayerRepository.sanitizeKey("../../etc/passwd"));

        try (JsonPlayerRepository repo = new JsonPlayerRepository(tempDir)) {
            GameWorld world1 = new GameWorld(config, skills, new Random(5L), repo);
            UUID s1 = UUID.randomUUID();
            RecordingSender sender1 = new RecordingSender();
            world1.enqueue(new ServerCommand.Login(s1, null, 1, "NftHero", EntityState.ACTIVE, sender1));
            world1.tick();

            PlayerEntity hero = world1.findPlayerBySession(s1);
            assertNotNull(hero);
            // Simula futuro modulo mmo-web3 selando o personagem para venda como NFT
            world1.enqueue(new ServerCommand.UpdatePlayerState(hero.entityId(), EntityState.SEALED));
            world1.enqueue(new ServerCommand.Disconnect(s1));
            world1.tick();
            repo.awaitPendingSaves();

            GameWorld world2 = new GameWorld(config, skills, new Random(6L), repo);
            UUID s2 = UUID.randomUUID();
            RecordingSender sender2 = new RecordingSender();
            world2.enqueue(new ServerCommand.Login(s2, null, 1, "NftHero", EntityState.ACTIVE, sender2));
            world2.tick();

            assertTrue(sender2.closed, "Personagem salvo como SEALED deve ser bloqueado no login");
            assertEquals(0, world2.playerCount());
        }
    }

    @Test
    void shouldHealWithPotionRespectingCooldownAndRegenerateInVillageAndOutOfCombat() throws Exception {
        WorldConfig config = WorldConfigLoader.loadDefault();
        GameWorld world = new GameWorld(config, new Random(9L));

        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "Healer", EntityState.ACTIVE, sender));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        assertNotNull(player);

        // 1. Pocao de Vida [Q] restaura +80 HP e impoe cooldown de 8s
        player.setHp(50);
        world.enqueue(new ServerCommand.Interact(sessionId, playerId));
        world.tick();
        assertEquals(130, player.hp());

        // Spam imediato de [Q] deve ser ignorado pelo cooldown autoritativo
        world.enqueue(new ServerCommand.Interact(sessionId, playerId));
        world.tick();
        assertEquals(130, player.hp());

        // 2. Regeneracao rapida na Vila Segura (0,0): +15 HP apos 1 segundo (20 ticks)
        for (int t = 0; t < 20; t++) {
            world.tick();
        }
        assertEquals(145, player.hp());

        // 3. Fora da Vila logo apos sofrer dano: nao regenera durante 3 segundos (60 ticks), depois regenera +5 HP/s
        player.setPosition(20.0f, 0.0f, 20.0f, 0.0f);
        player.setHp(100);
        player.markDamaged();
        for (int t = 0; t < 40; t++) {
            world.tick();
        }
        assertEquals(100, player.hp(), "Nao deve regenerar no campo enquanto em combate (< 3s)");

        for (int t = 0; t < 40; t++) {
            world.tick();
        }
        assertTrue(player.hp() >= 105, "Apos 3s fora de combate no campo, deve regenerar +5 HP/s");
    }

    private static final class RecordingSender implements SessionSender {
        final List<Packet> sent = new ArrayList<>();
        boolean closed = false;

        @Override
        public void send(Packet packet) {
            sent.add(packet);
        }

        @Override
        public void close() {
            closed = true;
        }
    }
}
