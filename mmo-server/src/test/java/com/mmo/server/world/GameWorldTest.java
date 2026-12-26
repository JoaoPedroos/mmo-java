package com.mmo.server.world;

import com.mmo.server.config.WorldConfig;
import com.mmo.server.config.WorldConfigLoader;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameWorldTest {

    private static final UUID GOBLIN_UUID = UUID.fromString("00000000-0000-4000-8000-000000000101");

    private WorldConfig config;
    private GameWorld world;

    @BeforeEach
    void setUp() throws IOException {
        config = WorldConfigLoader.loadDefault();
        world = new GameWorld(config, new Random(42L));
    }

    @Test
    void shouldHandleMultiPlayerLoginSpawnsAndDisconnectDespawn() {
        UUID sessionA = UUID.randomUUID();
        UUID playerAId = UUID.randomUUID();
        RecordingSender senderA = new RecordingSender();

        world.enqueue(new ServerCommand.Login(sessionA, playerAId, 1, "HeroA", EntityState.ACTIVE, senderA));
        world.tick();

        assertEquals(1, world.playerCount());
        // LoginSuccess + PlayerVitals + PlayerProgression + (mobs * 2 [Spawn+Vitals]) + worldObjects
        int expectedInitialPackets = 3 + (world.mobCount() * 2) + world.worldObjectCount();
        assertEquals(expectedInitialPackets, senderA.sent.size());
        assertTrue(senderA.sent.get(0) instanceof Packet.LoginSuccess);
        Packet.LoginSuccess loginA = (Packet.LoginSuccess) senderA.sent.get(0);
        assertEquals(playerAId, loginA.playerEntityId());
        assertEquals(1L, loginA.serverTick());

        assertTrue(senderA.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityVitals v && v.entityId().equals(playerAId) && v.currentHp() == 200));
        assertTrue(senderA.sent.stream().anyMatch(p ->
                p instanceof Packet.PlayerProgression prog && prog.combatLevel() == 1 && prog.unlockedSkillIds().equals(List.of((short) 0))));
        assertTrue(senderA.sent.stream().anyMatch(p ->
                p instanceof Packet.EntitySpawn s && s.entityId().equals(GOBLIN_UUID) && s.entityType() == EntityType.MONSTER));
        assertTrue(senderA.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityVitals v && v.entityId().equals(GOBLIN_UUID) && v.currentHp() == 120));
        assertTrue(senderA.sent.stream().anyMatch(p ->
                p instanceof Packet.EntitySpawn s && s.entityType() == EntityType.NPC && "Ferreiro".equals(s.name())));
        assertTrue(senderA.sent.stream().anyMatch(p ->
                p instanceof Packet.EntitySpawn s && s.entityType() == EntityType.RESOURCE_NODE && "Aco Sombrio".equals(s.name())));

        // Segundo jogador entra
        senderA.sent.clear();
        UUID sessionB = UUID.randomUUID();
        UUID playerBId = UUID.randomUUID();
        RecordingSender senderB = new RecordingSender();

        world.enqueue(new ServerCommand.Login(sessionB, playerBId, 1, "HeroB", EntityState.ACTIVE, senderB));
        world.tick();

        assertEquals(2, world.playerCount());
        // HeroA recebeu spawn do HeroB
        assertTrue(senderA.sent.stream().anyMatch(p ->
                p instanceof Packet.EntitySpawn s && s.entityId().equals(playerBId) && s.entityType() == EntityType.PLAYER));
        // HeroB recebeu LoginSuccess + spawn do HeroA + spawn do Goblin
        assertTrue(senderB.sent.stream().anyMatch(p ->
                p instanceof Packet.LoginSuccess l && l.playerEntityId().equals(playerBId)));
        assertTrue(senderB.sent.stream().anyMatch(p ->
                p instanceof Packet.EntitySpawn s && s.entityId().equals(playerAId)));
        assertTrue(senderB.sent.stream().anyMatch(p ->
                p instanceof Packet.EntitySpawn s && s.entityId().equals(GOBLIN_UUID)));

        // HeroB desconecta
        senderA.sent.clear();
        world.enqueue(new ServerCommand.Disconnect(sessionB));
        world.tick();

        assertEquals(1, world.playerCount());
        assertNull(world.findPlayerById(playerBId));
        assertTrue(senderA.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityDespawn d && d.entityId().equals(playerBId)));
    }

    @Test
    void shouldClampPlayerSpeedAndIgnoreFlyAndFloodAttempts() {
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();

        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "SpeedTester", EntityState.ACTIVE, sender));
        world.tick();
        sender.sent.clear();

        // Inunda 50 pedidos de teleporte/fly no mesmo tick
        for (int i = 0; i < 50; i++) {
            world.enqueue(new ServerCommand.Move(sessionId, 500.0f, 120.0f, 0.0f));
        }
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        assertNotNull(player);
        assertEquals(world.maxPlayerStepPerTick(), player.x(), 1e-4f);
        assertEquals(0.0f, player.y(), 1e-6f); // Mantem no chao autoritativo
        assertEquals(0.0f, player.z(), 1e-4f);
        assertTrue(sender.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityPosition pos && pos.entityId().equals(playerId)));
    }

    @Test
    void shouldRejectLoginAndActionsForSealedOrBannedEntities() {
        RecordingSender sealedSender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(UUID.randomUUID(), UUID.randomUUID(), 1, "SealedHero", EntityState.SEALED, sealedSender));

        RecordingSender bannedSender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(UUID.randomUUID(), UUID.randomUUID(), 1, "BannedHero", EntityState.BANNED, bannedSender));

        world.tick();

        assertEquals(0, world.playerCount());
        assertTrue(sealedSender.closed);
        assertTrue(bannedSender.closed);

        // Jogador ACTIVE que passa a SEALED nao pode mais se mover nem enviar chat
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender activeSender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "ActiveHero", EntityState.ACTIVE, activeSender));
        world.tick();
        activeSender.sent.clear();

        world.enqueue(new ServerCommand.UpdatePlayerState(playerId, EntityState.SEALED));
        world.enqueue(new ServerCommand.Move(sessionId, 10.0f, 0.0f, 0.0f));
        world.enqueue(new ServerCommand.Chat(sessionId, "Nao deveria enviar"));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        assertEquals(EntityState.SEALED, player.state());
        assertEquals(0.0f, player.x(), 1e-6f);
        assertFalse(activeSender.sent.stream().anyMatch(p -> p instanceof Packet.ChatMessage));
    }

    @Test
    void shouldPatrolGoblinDeterministicallyWithinPatrolRadiusAndBroadcastPositions() {
        UUID sessionId = UUID.randomUUID();
        RecordingSender observer = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, UUID.randomUUID(), 1, "Observer", EntityState.ACTIVE, observer));
        world.tick();
        observer.sent.clear();

        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        assertNotNull(goblin);
        assertEquals(MobAiState.IDLE, goblin.aiState());

        boolean sawPatrolState = false;
        boolean returnedToIdle = false;
        float maxDistFromSpawn = 0.0f;

        for (int t = 0; t < 200; t++) {
            world.tick();
            float dist = (float) Math.sqrt(goblin.distanceSquaredToSpawn());
            maxDistFromSpawn = Math.max(maxDistFromSpawn, dist);
            if (goblin.aiState() == MobAiState.PATROL) {
                sawPatrolState = true;
            } else if (sawPatrolState && goblin.aiState() == MobAiState.IDLE) {
                returnedToIdle = true;
                break;
            }
        }

        assertTrue(sawPatrolState, "Goblin deveria entrar em PATROL apos pausa IDLE");
        assertTrue(returnedToIdle, "Goblin deveria concluir o waypoint e retornar para IDLE");
        assertTrue(maxDistFromSpawn <= goblin.template().patrolRadius() + 0.01f,
                "Goblin nao pode sair do raio de patrulha");
        assertTrue(observer.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityPosition pos && pos.entityId().equals(GOBLIN_UUID)));
    }

    @Test
    void shouldChasePlayerInAggroRadiusAndReturnOnLeash() {
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "Bait", EntityState.ACTIVE, sender));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        assertNotNull(player);
        assertNotNull(goblin);

        // Posiciona jogador dentro do raio de aggro (6.0 u) do spawn (10, -10)
        player.setPosition(10.0f, 0.0f, -6.0f, 0.0f);
        world.tick();
        assertEquals(MobAiState.CHASE, goblin.aiState());

        // Afasta jogador alem do leashRadius (16.0 u) e simula perseguicao ate exceder leash
        player.setPosition(-20.0f, 0.0f, -10.0f, 0.0f);
        boolean enteredReturn = false;
        for (int t = 0; t < 120; t++) {
            world.tick();
            if (goblin.aiState() == MobAiState.RETURN) {
                enteredReturn = true;
                break;
            }
        }
        assertTrue(enteredReturn, "Goblin deveria acionar RETURN ao ultrapassar leashRadius");

        // Continua simulando ate voltar ao spawn e resetar para IDLE
        boolean backAtSpawn = false;
        for (int t = 0; t < 120; t++) {
            world.tick();
            if (goblin.aiState() == MobAiState.IDLE) {
                backAtSpawn = true;
                break;
            }
        }
        assertTrue(backAtSpawn, "Goblin deveria retornar ao spawnPoint e voltar para IDLE");
        assertEquals(goblin.maxHp(), goblin.hp());
    }

    @Test
    void shouldDespawnAndRespawnGoblinWhenDead() {
        UUID sessionId = UUID.randomUUID();
        RecordingSender observer = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, UUID.randomUUID(), 1, "Observer", EntityState.ACTIVE, observer));
        world.tick();
        observer.sent.clear();

        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        assertNotNull(goblin);

        goblin.setHp(0);
        world.tick();

        assertEquals(MobAiState.DEAD, goblin.aiState());
        assertTrue(observer.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityDespawn d && d.entityId().equals(GOBLIN_UUID)));

        observer.sent.clear();
        int respawnTicks = goblin.template().respawnSeconds() * world.tickRateHz();
        for (int t = 0; t < respawnTicks; t++) {
            world.tick();
        }

        assertEquals(MobAiState.IDLE, goblin.aiState());
        assertEquals(goblin.maxHp(), goblin.hp());
        assertEquals(goblin.spawnX(), goblin.x(), 1e-4f);
        assertEquals(goblin.spawnZ(), goblin.z(), 1e-4f);
        assertTrue(observer.sent.stream().anyMatch(p ->
                p instanceof Packet.EntitySpawn s && s.entityId().equals(GOBLIN_UUID)));
        assertTrue(observer.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityVitals v && v.entityId().equals(GOBLIN_UUID) && v.currentHp() == 120));
    }

    @Test
    void shouldAllowPlayerToKillGoblinInFiveHitsRespectingCooldown() {
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "Slayer", EntityState.ACTIVE, sender));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        assertNotNull(player);
        assertNotNull(goblin);

        // Posiciona jogador a 2.0 unidades do Goblin (dentro de attackRange = 2.6)
        player.setPosition(goblin.x(), 0.0f, goblin.z() + 2.0f, 0.0f);
        sender.sent.clear();

        // 1o golpe -> 120 - 25 = 95 HP e aciona CHASE
        world.enqueue(new ServerCommand.Attack(sessionId, GOBLIN_UUID, (short) 0));
        world.tick();

        assertEquals(95, goblin.hp());
        assertTrue(sender.sent.stream().anyMatch(p ->
                p instanceof Packet.CombatHit h
                        && h.attackerEntityId().equals(playerId)
                        && h.targetEntityId().equals(GOBLIN_UUID)
                        && h.damage() == 25
                        && h.targetRemainingHp() == 95));

        // Golpes restantes (4 golpes * 25 = 100 >= 95 -> morre no 5o golpe)
        int cooldown = world.playerAttackCooldownTicks();
        for (int hit = 0; hit < 4; hit++) {
            for (int wait = 0; wait < cooldown; wait++) {
                world.tick();
            }
            // Mantem dentro do alcance caso o Goblin tenha se mexido
            player.setPosition(goblin.x(), 0.0f, goblin.z() + 1.5f, 0.0f);
            world.enqueue(new ServerCommand.Attack(sessionId, GOBLIN_UUID, (short) 0));
            world.tick();
        }

        assertEquals(0, goblin.hp());
        assertEquals(MobAiState.DEAD, goblin.aiState());
        assertTrue(sender.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityDespawn d && d.entityId().equals(GOBLIN_UUID)));
    }

    @Test
    void shouldDealAuthoritativeGoblinDamageAndRespawnPlayerAtStarterPlaza() {
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "Tank", EntityState.ACTIVE, sender));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        assertNotNull(player);
        assertNotNull(goblin);

        // Coloca jogador colado ao Goblin com 10 HP restantes
        player.setPosition(goblin.x(), 0.0f, goblin.z() + 1.0f, 0.0f);
        player.setHp(10);
        sender.sent.clear();

        // Tick 1: aggro -> CHASE; Tick 2: dist <= attackRange -> ATTACK; Tick 3: aplica 12 de dano -> respawn e RETURN
        for (int i = 0; i < 3; i++) {
            world.tick();
        }

        assertTrue(sender.sent.stream().anyMatch(p ->
                p instanceof Packet.CombatHit h
                        && h.attackerEntityId().equals(GOBLIN_UUID)
                        && h.targetEntityId().equals(playerId)
                        && h.damage() == 12
                        && h.targetRemainingHp() == 0));

        // Jogador renasceu no spawn (0, 0, 0) com HP cheio e Goblin iniciou RETURN
        assertEquals(200, player.hp());
        assertEquals(0.0f, player.x(), 1e-4f);
        assertEquals(0.0f, player.z(), 1e-4f);
        assertEquals(MobAiState.RETURN, goblin.aiState());

        // Tick 4: como o Goblin ja estava no spawnPoint, conclui RETURN e volta para IDLE
        world.tick();
        assertEquals(MobAiState.IDLE, goblin.aiState());
    }

    @Test
    void shouldMineDarksteelOreLevelUpMiningAndRefineWeaponAtBlacksmith() {
        UUID oreId = UUID.fromString("00000000-0000-4000-8000-000000000301");
        UUID blacksmithId = UUID.fromString("00000000-0000-4000-8000-000000000201");
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();

        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "MinerSmith", EntityState.ACTIVE, sender));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        WorldObjectEntity ore = world.findWorldObjectById(oreId);
        WorldObjectEntity smith = world.findWorldObjectById(blacksmithId);
        assertNotNull(player);
        assertNotNull(ore);
        assertNotNull(smith);

        // Posiciona perto do Veio de Aco Sombrio e minera 3 vezes (2 + 2 + 2 = 6 -> sobe para Mineracao Nv.2!)
        player.setPosition(ore.x() + 1.5f, 0.0f, ore.z(), 0.0f);
        for (int m = 0; m < 3; m++) {
            world.enqueue(new ServerCommand.Interact(sessionId, oreId));
            world.tick();
            for (int wait = 0; wait < 25; wait++) {
                world.tick();
            }
        }
        assertEquals(6, player.oreBalance());
        assertEquals(2, player.miningLevel());

        // 4a mineracao com Nv.2 rende +3 minerios (Total: 9)
        world.enqueue(new ServerCommand.Interact(sessionId, oreId));
        world.tick();
        assertEquals(9, player.oreBalance());

        // Vai ate o Ferreiro na praca e refina +0 -> +1 (custa 3, 100% sucesso) e +1 -> +2 (custa 5, 100% sucesso)
        for (int wait = 0; wait < 25; wait++) {
            world.tick();
        }
        player.setPosition(smith.x() + 1.5f, 0.0f, smith.z(), 0.0f);

        world.enqueue(new ServerCommand.Interact(sessionId, blacksmithId));
        world.tick();
        assertEquals(1, player.weaponRefineLevel());
        assertEquals(6, player.oreBalance());
        assertEquals(31, world.computePlayerTotalAttackDamage(player));

        for (int wait = 0; wait < 20; wait++) {
            world.tick();
        }
        world.enqueue(new ServerCommand.Interact(sessionId, blacksmithId));
        world.tick();
        assertEquals(2, player.weaponRefineLevel());
        assertEquals(1, player.oreBalance());
        assertEquals(37, world.computePlayerTotalAttackDamage(player));
    }

    @Test
    void shouldNotAwakenSkillOnNormalGoblinAndSpawnBossChestOnWorldBossKill() {
        UUID bossId = UUID.fromString("00000000-0000-4000-8000-000000000199");
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();

        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "BossHunter", EntityState.ACTIVE, sender));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        MobEntity boss = world.findMobById(bossId);
        assertNotNull(player);
        assertNotNull(goblin);
        assertNotNull(boss);
        assertTrue(boss.isBoss());

        // 1. Abate de Goblin comum NAO desperta skill nem gera bau (apenas maestria + Aco Sombrio)
        goblin.setHp(10);
        player.setPosition(goblin.x(), 0.0f, goblin.z() + 1.8f, 0.0f);
        world.enqueue(new ServerCommand.Attack(sessionId, GOBLIN_UUID, (short) 0));
        world.tick();

        assertEquals(1, player.combatKills());
        assertEquals(1, player.oreBalance());
        assertEquals(1, player.unlockedSkillCount(), "Mob comum nao deve despertar skill");
        assertTrue(world.findWorldObjectsByRole(GameWorld.ROLE_BOSS_CHEST).isEmpty());

        // 2. Abate do World Boss Rei Goblin faz spawn do Bau do World Boss no chao
        boss.setHp(10);
        player.setPosition(boss.x(), 0.0f, boss.z() + 1.8f, 0.0f);
        sender.sent.clear();
        for (int attempt = 0; attempt < 10 && boss.hp() > 0; attempt++) {
            for (int w = 0; w < world.playerAttackCooldownTicks(); w++) {
                world.tick();
            }
            world.enqueue(new ServerCommand.Attack(sessionId, bossId, (short) 0));
            world.tick();
        }

        List<WorldObjectEntity> chests = world.findWorldObjectsByRole(GameWorld.ROLE_BOSS_CHEST);
        assertEquals(1, chests.size(), "Abate do World Boss deve criar exatamente 1 Bau no chao");
        WorldObjectEntity chest = chests.get(0);
        assertEquals(boss.x(), chest.x(), 0.01f);
        assertEquals(boss.z(), chest.z(), 0.01f);
        assertTrue(sender.sent.stream().anyMatch(p ->
                p instanceof Packet.EntitySpawn s && s.entityId().equals(chest.entityId())));
        assertTrue(sender.sent.stream().anyMatch(p ->
                p instanceof Packet.ChatMessage c && c.message().contains("[WORLD BOSS]")));

        // 3. Tentar abrir o bau fora do alcance e rejeitado (anti-reach)
        player.setPosition(0.0f, 0.0f, 0.0f, 0.0f);
        world.enqueue(new ServerCommand.Interact(sessionId, chest.entityId()));
        world.tick();
        assertEquals(1, world.findWorldObjectsByRole(GameWorld.ROLE_BOSS_CHEST).size());

        // 4. Abrir o bau no alcance consome o bau e entrega saque; 2a abertura do mesmo UUID e bloqueada (anti-dupe)
        int oreBeforeChest = player.oreBalance();
        int refineBeforeChest = player.weaponRefineLevel();
        int skillsBeforeChest = player.unlockedSkillCount();
        player.setPosition(chest.x() + 1.2f, 0.0f, chest.z(), 0.0f);
        sender.sent.clear();
        world.enqueue(new ServerCommand.Interact(sessionId, chest.entityId()));
        world.tick();

        assertTrue(world.findWorldObjectsByRole(GameWorld.ROLE_BOSS_CHEST).isEmpty(), "Bau deve despawnar ao ser aberto");
        assertTrue(sender.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityDespawn d && d.entityId().equals(chest.entityId())));
        boolean gotAnyLoot = player.oreBalance() > oreBeforeChest
                || player.weaponRefineLevel() > refineBeforeChest
                || player.unlockedSkillCount() > skillsBeforeChest;
        assertTrue(gotAnyLoot, "Bau do World Boss deve entregar saque valido");

        // Tentativa de reabrir o mesmo bau nao altera nada
        int oreAfter = player.oreBalance();
        int refineAfter = player.weaponRefineLevel();
        int skillsAfter = player.unlockedSkillCount();
        for (int w = 0; w < 25; w++) {
            world.tick();
        }
        world.enqueue(new ServerCommand.Interact(sessionId, chest.entityId()));
        world.tick();
        assertEquals(oreAfter, player.oreBalance());
        assertEquals(refineAfter, player.weaponRefineLevel());
        assertEquals(skillsAfter, player.unlockedSkillCount());
    }

    @Test
    void shouldAwakenSkillFromBossChestWhenLuckyAndAllowCastingIt() throws Exception {
        // Catalogo deterministico com 100% de chance no bau para validar o fluxo de despertar + cast da skill
        var defaultSkills = com.mmo.server.config.SkillCatalogLoader.loadDefault();
        var luckyCatalog = new com.mmo.server.config.SkillCatalog(
                defaultSkills.schemaVersion(),
                0.0f,
                1.0f,
                false,
                defaultSkills.skills()
        );
        GameWorld luckyWorld = new GameWorld(config, luckyCatalog, new Random(7L));
        UUID bossId = UUID.fromString("00000000-0000-4000-8000-000000000199");
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();

        luckyWorld.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "LuckySlayer", EntityState.ACTIVE, sender));
        luckyWorld.tick();

        PlayerEntity player = luckyWorld.findPlayerById(playerId);
        MobEntity boss = luckyWorld.findMobById(bossId);
        boss.setHp(10);
        player.setPosition(boss.x(), 0.0f, boss.z() + 1.8f, 0.0f);
        luckyWorld.enqueue(new ServerCommand.Attack(sessionId, bossId, (short) 0));
        luckyWorld.tick();

        WorldObjectEntity chest = luckyWorld.findWorldObjectsByRole(GameWorld.ROLE_BOSS_CHEST).get(0);
        luckyWorld.enqueue(new ServerCommand.Interact(sessionId, chest.entityId()));
        luckyWorld.tick();

        assertEquals(2, player.unlockedSkillCount(), "Bau sortudo deve despertar uma nova skill");
        short awakenedSkillId = player.unlockedSkillIdsSnapshot().get(1);
        assertTrue(awakenedSkillId > 0);

        // Testa uso real da skill despertada em um Goblin comum com dano maior que o basico (25)
        for (int w = 0; w < luckyWorld.playerAttackCooldownTicks(); w++) {
            luckyWorld.tick();
        }
        MobEntity goblin = luckyWorld.findMobById(GOBLIN_UUID);
        player.setPosition(goblin.x(), 0.0f, goblin.z() + 1.8f, 0.0f);
        luckyWorld.enqueue(new ServerCommand.Attack(sessionId, GOBLIN_UUID, awakenedSkillId));
        luckyWorld.tick();

        assertTrue(goblin.hp() < 95, "Skill despertada no Bau do Boss deve causar dano > 25");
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
