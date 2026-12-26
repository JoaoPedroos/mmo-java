package com.mmo.server.world;

import com.mmo.server.config.SkillCatalog;
import com.mmo.server.config.SkillCatalog.SkillDefinition;
import com.mmo.server.config.SkillCatalogLoader;
import com.mmo.server.config.WorldConfig;
import com.mmo.server.config.WorldConfig.EconomyConfig;
import com.mmo.server.config.WorldConfig.MobTemplateConfig;
import com.mmo.server.config.WorldConfig.PositionConfig;
import com.mmo.server.config.WorldConfig.SpawnConfig;
import com.mmo.server.config.WorldConfig.WorldBounds;
import com.mmo.server.config.WorldConfig.WorldObjectConfig;
import com.mmo.server.persistence.PlayerRepository;
import com.mmo.server.persistence.PlayerSaveData;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Estado autoritativo do mundo de jogo.
 *
 * Toda mutacao de estado ocorre exclusivamente dentro de {@link #tick()},
 * consumindo comandos enfileirados de forma thread-safe pelas threads do Netty.
 */
public final class GameWorld {

    public static final int SUPPORTED_PROTOCOL_VERSION = 1;
    public static final short BASIC_ATTACK_SKILL_ID = 0;
    public static final String ROLE_BOSS_CHEST = "BOSS_CHEST";
    public static final int SELF_HEAL_AMOUNT = 80;
    public static final int SELF_HEAL_COOLDOWN_MS = 8000;
    public static final int FORGE_ORE_COST = 8;
    private static final int MAX_MARKET_PRICE = 10_000;
    private static final String SYSTEM_SENDER = "Sistema";
    private static final float POSITION_EPSILON_SQ = 1e-6f;
    private static final float TWO_PI = (float) (Math.PI * 2.0);
    private static final int BOSS_CHEST_LIFETIME_TICKS = 1200; // 60s a 20 ticks/s
    private static final float BOSS_CHEST_RANGE_SQ = 3.2f * 3.2f;
    private static final float VILLAGE_SAFE_CENTER_X = -1.0f;
    private static final float VILLAGE_SAFE_CENTER_Z = -1.0f;
    private static final float VILLAGE_SAFE_RADIUS_SQ = 7.5f * 7.5f;
    private static final int VILLAGE_REGEN_PER_SEC = 15;
    private static final int FIELD_REGEN_PER_SEC = 5;
    private static final int OUT_OF_COMBAT_TICKS = 60; // 3s sem sofrer dano

    private final WorldConfig config;
    private final SkillCatalog skillCatalog;
    private final EconomyConfig economy;
    private final Random random;
    private final PlayerRepository playerRepository;
    private final int tickRateHz;
    private final float fixedDeltaSeconds;
    private final float groundY;
    private final WorldBounds bounds;
    private final float maxPlayerStepPerTick;
    private final int basePlayerAttackDamage;
    private final int playerAttackCooldownTicks;
    private final float miningRangeSq;
    private final int miningCooldownTicks;
    private final float blacksmithRangeSq;
    private final int refineCooldownTicks;
    private final int selfHealCooldownTicks;

    private final ConcurrentLinkedQueue<ServerCommand> commandQueue = new ConcurrentLinkedQueue<>();
    private final List<PlayerEntity> players = new ArrayList<>();
    private final Map<UUID, PlayerEntity> playersBySession = new HashMap<>();
    private final Map<UUID, PlayerEntity> playersById = new HashMap<>();
    private final List<MobEntity> mobs = new ArrayList<>();
    private final Map<UUID, MobEntity> mobsById = new HashMap<>();
    private final List<WorldObjectEntity> worldObjects = new ArrayList<>();
    private final Map<UUID, WorldObjectEntity> worldObjectsById = new HashMap<>();
    private final List<MarketListing> marketListings = new ArrayList<>();
    private int nextMarketListingId = 1;

    private long currentTick = 0L;

    public GameWorld(WorldConfig config) {
        this(config, loadDefaultSkillCatalog(config), new Random(), PlayerRepository.noOp());
    }

    public GameWorld(WorldConfig config, Random random) {
        this(config, loadDefaultSkillCatalog(config), random, PlayerRepository.noOp());
    }

    public GameWorld(WorldConfig config, SkillCatalog skillCatalog, Random random) {
        this(config, skillCatalog, random, PlayerRepository.noOp());
    }

    public GameWorld(WorldConfig config, SkillCatalog skillCatalog, Random random, PlayerRepository playerRepository) {
        this.config = Objects.requireNonNull(config, "config");
        this.skillCatalog = Objects.requireNonNull(skillCatalog, "skillCatalog");
        this.economy = config.economy();
        this.random = Objects.requireNonNull(random, "random");
        this.playerRepository = Objects.requireNonNull(playerRepository, "playerRepository");
        this.tickRateHz = config.world().tickRateHz();
        this.fixedDeltaSeconds = 1.0f / tickRateHz;
        this.groundY = config.world().groundY();
        this.bounds = config.world().bounds();
        this.maxPlayerStepPerTick = config.playerDefaults().moveSpeed()
                * fixedDeltaSeconds
                * config.playerDefaults().maxAllowedSpeedMultiplier();
        this.basePlayerAttackDamage = config.playerDefaults().attackDamage();
        this.playerAttackCooldownTicks = msToTicks(config.playerDefaults().attackCooldownMs());
        this.miningRangeSq = economy.miningRange() * economy.miningRange();
        this.miningCooldownTicks = msToTicks(economy.miningCooldownMs());
        this.blacksmithRangeSq = economy.blacksmithInteractRange() * economy.blacksmithInteractRange();
        this.refineCooldownTicks = msToTicks(economy.refineCooldownMs());
        this.selfHealCooldownTicks = msToTicks(SELF_HEAL_COOLDOWN_MS);

        spawnInitialMobs();
        spawnInitialWorldObjects();
    }

    public void saveAllPlayersAsync() {
        for (int i = 0; i < players.size(); i++) {
            playerRepository.saveAsync(players.get(i).toSaveData());
        }
    }

    private static SkillCatalog loadDefaultSkillCatalog(WorldConfig config) {
        try {
            return SkillCatalogLoader.loadDefault();
        } catch (IOException e) {
            return new SkillCatalog(
                    2,
                    0.0f,
                    0.22f,
                    false,
                    List.of(new SkillDefinition(
                            BASIC_ATTACK_SKILL_ID,
                            "basic_strike",
                            "Golpe Basico",
                            "COMMON",
                            "STARTER",
                            0,
                            1.0f,
                            config.playerDefaults().attackRange(),
                            config.playerDefaults().attackCooldownMs(),
                            false
                    ))
            );
        }
    }

    private void spawnInitialMobs() {
        List<SpawnConfig> spawns = config.spawns();
        for (int i = 0; i < spawns.size(); i++) {
            SpawnConfig spawn = spawns.get(i);
            MobTemplateConfig template = config.findMobTemplate(spawn.templateId());
            PositionConfig pos = spawn.position();
            float clampedX = bounds.clampX(pos.x());
            float clampedZ = bounds.clampZ(pos.z());
            int initialIdleTicks = randomPauseTicks(template);

            MobEntity mob = new MobEntity(
                    spawn.entityId(),
                    spawn.spawnId(),
                    template,
                    clampedX,
                    groundY,
                    clampedZ,
                    pos.yaw(),
                    initialIdleTicks
            );
            mobs.add(mob);
            mobsById.put(mob.entityId(), mob);
        }
    }

    private void spawnInitialWorldObjects() {
        List<WorldObjectConfig> objs = config.worldObjects();
        for (int i = 0; i < objs.size(); i++) {
            WorldObjectConfig cfg = objs.get(i);
            PositionConfig pos = cfg.position();
            WorldObjectEntity obj = new WorldObjectEntity(
                    cfg.entityId(),
                    cfg.objectId(),
                    cfg.entityType(),
                    cfg.displayName(),
                    cfg.role(),
                    cfg.sealable(),
                    bounds.clampX(pos.x()),
                    groundY,
                    bounds.clampZ(pos.z()),
                    pos.yaw()
            );
            worldObjects.add(obj);
            worldObjectsById.put(obj.entityId(), obj);
        }
    }

    public void enqueue(ServerCommand command) {
        if (command != null) {
            commandQueue.offer(command);
        }
    }

    public void tick() {
        currentTick++;
        decrementPlayerCooldowns();
        drainCommands();
        updatePlayers();
        updateMobs();
        updateDynamicWorldObjects();
    }

    private void updateDynamicWorldObjects() {
        for (int i = worldObjects.size() - 1; i >= 0; i--) {
            WorldObjectEntity obj = worldObjects.get(i);
            if (obj.isTemporary() && obj.tickLifetimeExpired()) {
                worldObjects.remove(i);
                worldObjectsById.remove(obj.entityId());
                broadcast(new Packet.EntityDespawn(obj.entityId()));
            }
        }
    }

    public int tickRateHz() {
        return tickRateHz;
    }

    public float fixedDeltaSeconds() {
        return fixedDeltaSeconds;
    }

    public float maxPlayerStepPerTick() {
        return maxPlayerStepPerTick;
    }

    public int playerAttackCooldownTicks() {
        return playerAttackCooldownTicks;
    }

    public long currentTick() {
        return currentTick;
    }

    public int playerCount() {
        return players.size();
    }

    public int mobCount() {
        return mobs.size();
    }

    public int worldObjectCount() {
        return worldObjects.size();
    }

    public PlayerEntity findPlayerById(UUID playerId) {
        return playersById.get(playerId);
    }

    public PlayerEntity findPlayerBySession(UUID sessionId) {
        return playersBySession.get(sessionId);
    }

    public MobEntity findMobById(UUID mobId) {
        return mobsById.get(mobId);
    }

    public WorldObjectEntity findWorldObjectById(UUID objectId) {
        return worldObjectsById.get(objectId);
    }

    public List<WorldObjectEntity> findWorldObjectsByRole(String role) {
        List<WorldObjectEntity> matches = new ArrayList<>();
        for (int i = 0; i < worldObjects.size(); i++) {
            WorldObjectEntity obj = worldObjects.get(i);
            if (obj.role().equals(role)) {
                matches.add(obj);
            }
        }
        return matches;
    }

    public List<MarketListing> marketListingsSnapshot() {
        return List.copyOf(marketListings);
    }

    public int computePlayerTotalAttackDamage(PlayerEntity player) {
        int raw = basePlayerAttackDamage
                + refineBonusDamage(player.weaponRefineLevel())
                + player.equippedForgedBonusAttack();
        return Math.max(1, Math.round(raw * (1.0f + player.playerClass().damageBonusMultiplier())));
    }

    public CombatStats computePlayerCombatStats(PlayerEntity player) {
        WorldConfig.PlayerDefaults defaults = config.playerDefaults();
        int levelBonus = Math.max(0, player.combatLevel() - 1);
        int attack = computePlayerTotalAttackDamage(player);
        int defense = defaults.defense() + (levelBonus * 12) + player.playerClass().bonusDefense();
        int accuracy = defaults.accuracy()
                + (levelBonus * 110)
                + (player.weaponRefineLevel() * 65)
                + (player.equippedForgedBonusAttack() * 4)
                + player.playerClass().bonusAccuracy();
        int evasion = defaults.evasion() + (levelBonus * 95) + player.playerClass().bonusEvasion();
        float critRate = defaults.critRate() + (levelBonus * 0.01f) + player.playerClass().bonusCritRate();
        return new CombatStats(attack, defense, accuracy, evasion, critRate, CombatStats.DEFAULT_CRIT_MULTIPLIER);
    }

    public CombatStats computeMobCombatStats(MobEntity mob) {
        MobTemplateConfig t = mob.template();
        return new CombatStats(
                t.attackDamage(),
                t.defense(),
                t.accuracy(),
                t.evasion(),
                t.critRate(),
                CombatStats.DEFAULT_CRIT_MULTIPLIER
        );
    }

    public static int refineBonusDamage(int refineLevel) {
        return switch (Math.max(0, refineLevel)) {
            case 0 -> 0;
            case 1 -> 6;
            case 2 -> 12;
            case 3 -> 20;
            case 4 -> 30;
            case 5 -> 45;
            default -> 45 + ((refineLevel - 5) * 15);
        };
    }

    public int computeRefineOreCost(int currentRefineLevel) {
        return economy.refineBaseOreCost() + (Math.max(0, currentRefineLevel) * economy.refineOreCostPerLevel());
    }

    private void decrementPlayerCooldowns() {
        for (int i = 0; i < players.size(); i++) {
            players.get(i).decrementCooldowns();
        }
    }

    private void drainCommands() {
        ServerCommand command;
        while ((command = commandQueue.poll()) != null) {
            switch (command) {
                case ServerCommand.Login login -> handleLogin(login);
                case ServerCommand.Move move -> handleMove(move);
                case ServerCommand.Chat chat -> handleChat(chat);
                case ServerCommand.Attack attack -> handleAttack(attack);
                case ServerCommand.Interact interact -> handleInteract(interact);
                case ServerCommand.Disconnect disconnect -> handleDisconnect(disconnect);
                case ServerCommand.UpdatePlayerState update -> handleUpdatePlayerState(update);
            }
        }
    }

    private void handleLogin(ServerCommand.Login login) {
        if (login.protocolVersion() != SUPPORTED_PROTOCOL_VERSION) {
            login.sender().close();
            return;
        }
        if (playersBySession.containsKey(login.sessionId())) {
            return;
        }
        if (login.initialState() != EntityState.ACTIVE) {
            // Entidades SEALED ou BANNED nao podem entrar no mundo.
            login.sender().close();
            return;
        }

        Optional<PlayerSaveData> savedOpt = playerRepository.loadByName(login.clientName());
        if (savedOpt.isPresent() && savedOpt.get().state() != EntityState.ACTIVE) {
            // Personagens persistidos como SEALED (NFT selado) ou BANNED nao podem entrar no mundo.
            login.sender().close();
            return;
        }

        UUID playerId = login.requestedPlayerId() != null
                ? login.requestedPlayerId()
                : (savedOpt.isPresent() ? savedOpt.get().entityId() : UUID.randomUUID());
        if (playersById.containsKey(playerId)) {
            login.sender().close();
            return;
        }

        WorldConfig.PlayerDefaults defaults = config.playerDefaults();
        PositionConfig spawn = defaults.spawnPoint();
        float spawnX = bounds.clampX(spawn.x());
        float spawnZ = bounds.clampZ(spawn.z());

        UUID weaponId = savedOpt.isPresent() ? savedOpt.get().weaponId() : UUID.randomUUID();
        boolean sealable = savedOpt.isPresent() ? savedOpt.get().sealable() : defaults.sealable();

        PlayerEntity player = new PlayerEntity(
                playerId,
                weaponId,
                login.clientName(),
                login.sender(),
                login.initialState(),
                defaults.level(),
                defaults.maxHp(),
                sealable,
                spawnX,
                groundY,
                spawnZ,
                spawn.yaw()
        );
        if (savedOpt.isPresent()) {
            player.restoreFromSave(savedOpt.get());
        } else {
            playerRepository.saveAsync(player.toSaveData());
        }

        players.add(player);
        playersBySession.put(login.sessionId(), player);
        playersById.put(playerId, player);

        // 1. Confirma login do novo jogador com seu UUID, tick, HP e progressao inicial
        player.sender().send(new Packet.LoginSuccess(
                player.entityId(),
                player.x(),
                player.y(),
                player.z(),
                player.yaw(),
                currentTick
        ));
        Packet.EntityVitals newPlayerVitals = new Packet.EntityVitals(
                player.entityId(),
                player.hp(),
                player.maxHp()
        );
        player.sender().send(newPlayerVitals);
        sendProgression(player);
        if (savedOpt.isPresent()) {
            sendSystemMessage(
                    player,
                    "[SAVE] " + player.playerClass().displayName()
                            + " Nv." + player.combatLevel()
                            + " | Arma +" + player.weaponRefineLevel()
                            + " | Aco:" + player.oreBalance()
                            + " | Skills:" + player.unlockedSkillCount()
            );
        }

        // 2. Envia entidades ja presentes no mundo (outros jogadores, mobs vivos, NPCs e veios)
        Packet.EntitySpawn newPlayerSpawn = new Packet.EntitySpawn(
                player.entityId(),
                player.entityType(),
                player.name(),
                player.x(),
                player.y(),
                player.z(),
                player.yaw(),
                player.state()
        );

        for (int i = 0; i < players.size(); i++) {
            PlayerEntity other = players.get(i);
            if (other == player) {
                continue;
            }
            player.sender().send(new Packet.EntitySpawn(
                    other.entityId(),
                    other.entityType(),
                    other.name(),
                    other.x(),
                    other.y(),
                    other.z(),
                    other.yaw(),
                    other.state()
            ));
            player.sender().send(new Packet.EntityVitals(other.entityId(), other.hp(), other.maxHp()));
            other.sender().send(newPlayerSpawn);
            other.sender().send(newPlayerVitals);
        }

        for (int i = 0; i < mobs.size(); i++) {
            MobEntity mob = mobs.get(i);
            if (mob.aiState() == MobAiState.DEAD) {
                continue;
            }
            player.sender().send(new Packet.EntitySpawn(
                    mob.entityId(),
                    mob.entityType(),
                    mob.name(),
                    mob.x(),
                    mob.y(),
                    mob.z(),
                    mob.yaw(),
                    mob.state()
            ));
            player.sender().send(new Packet.EntityVitals(mob.entityId(), mob.hp(), mob.maxHp()));
        }

        for (int i = 0; i < worldObjects.size(); i++) {
            WorldObjectEntity obj = worldObjects.get(i);
            player.sender().send(new Packet.EntitySpawn(
                    obj.entityId(),
                    obj.entityType(),
                    obj.displayName(),
                    obj.x(),
                    obj.y(),
                    obj.z(),
                    obj.yaw(),
                    obj.state()
            ));
        }
    }

    private void handleMove(ServerCommand.Move move) {
        if (!Float.isFinite(move.targetX()) || !Float.isFinite(move.targetY()) || !Float.isFinite(move.targetZ())) {
            return;
        }
        PlayerEntity player = playersBySession.get(move.sessionId());
        if (player == null || !player.isActive() || !player.isAlive()) {
            return;
        }
        float clampedX = bounds.clampX(move.targetX());
        float clampedZ = bounds.clampZ(move.targetZ());
        player.setPendingMoveTarget(clampedX, clampedZ);
    }

    private void handleChat(ServerCommand.Chat chat) {
        PlayerEntity player = playersBySession.get(chat.sessionId());
        if (player == null || !player.isActive()) {
            return;
        }
        String trimmed = chat.message().trim();
        if (trimmed.startsWith("/")) {
            handleSlashCommand(player, trimmed);
            return;
        }
        broadcast(new Packet.ChatMessage(player.name(), chat.message()));
    }

    private void handleSlashCommand(PlayerEntity player, String rawCommand) {
        String[] parts = rawCommand.split("\\s+");
        String cmd = parts[0].toLowerCase(java.util.Locale.ROOT);
        switch (cmd) {
            case "/ajuda", "/help" -> sendSystemMessage(
                    player,
                    "[COMANDOS] /classe <guerreiro|minerador|ferreiro|lendario> | /forjar | /equipar | /vender <preco> | /mercado | /comprar <id> | /status"
            );
            case "/status" -> {
                sendCombatStatus(player);
                sendBackpackStatus(player);
            }
            case "/mochila", "/bolsa" -> sendBackpackStatus(player);
            case "/classe", "/class" -> handleClassCommand(player, parts.length >= 2 ? parts[1] : null);
            case "/forjar", "/forge" -> handleForgeWeaponCommand(player);
            case "/equipar", "/equip" -> handleEquipWeaponCommand(player);
            case "/vender", "/sell" -> handleMarketSellCommand(player, parts.length >= 2 ? parts[1] : null);
            case "/mercado", "/market" -> handleMarketListCommand(player);
            case "/comprar", "/buy" -> handleMarketBuyCommand(player, parts.length >= 2 ? parts[1] : null);
            default -> sendSystemMessage(player, "Comando desconhecido: " + cmd + ". Use /ajuda");
        }
    }

    private void sendCombatStatus(PlayerEntity player) {
        CombatStats st = computePlayerCombatStats(player);
        int critPct = Math.round(st.critRate() * 100.0f);
        sendSystemMessage(
                player,
                "[STATUS] Classe:" + player.playerClass().displayName()
                        + " | ATK:" + st.attack()
                        + " | DEF:" + st.defense()
                        + " | ACC:" + st.accuracy()
                        + " | EVA:" + st.evasion()
                        + " | CRIT:" + critPct + "%"
        );
    }

    private void sendBackpackStatus(PlayerEntity player) {
        ForgedWeapon eq = player.equippedForgedWeapon();
        ForgedWeapon st = player.stashedForgedWeapon();
        String eqStr = eq != null ? (eq.rarity() + " " + eq.name() + " (+" + eq.bonusAttack() + ")") : "Nenhuma";
        String stStr = st != null ? (st.rarity() + " " + st.name() + " (+" + st.bonusAttack() + ")") : "Vazia";
        sendSystemMessage(
                player,
                "[MOCHILA] Equip:" + eqStr
                        + " | Mochila:" + stStr
                        + " | MinVendaNv:" + economy.minMarketSellLevel()
        );
    }

    private void handleClassCommand(PlayerEntity player, String arg) {
        if (arg == null) {
            sendSystemMessage(
                    player,
                    "[CLASSE] Atual: " + player.playerClass().displayName()
                            + " | Troque com /classe guerreiro|arcanista|minerador|ferreiro|lendario"
            );
            return;
        }
        PlayerClass target = PlayerClass.parseCommandArg(arg);
        if (target == null) {
            sendSystemMessage(player, "[CLASSE] Opcoes: guerreiro, arcanista, minerador, ferreiro, lendario");
            return;
        }
        if (target == PlayerClass.ARCANISTA && player.combatLevel() < 2 && player.unlockedSkillCount() < 2) {
            sendSystemMessage(player, "[CLASSE] Arcanista exige Combate Nv.2 ou 1 Skill Despertada.");
            return;
        }
        if (target == PlayerClass.FERREIRO && player.miningLevel() < 2 && player.oreBalance() < 6) {
            sendSystemMessage(player, "[CLASSE] Ferreiro exige Mineracao Nv.2 ou 6 Aco Sombrio.");
            return;
        }
        if (target == PlayerClass.FERREIRO_LENDARIO
                && player.weaponRefineLevel() < 5
                && !player.hasSkill((short) 5)) {
            sendSystemMessage(player, "[CLASSE] Ferreiro Lendario (secreta) exige Arma +5 ou skill Mitica!");
            return;
        }

        player.setPlayerClass(target);
        broadcast(new Packet.EntityVitals(player.entityId(), player.hp(), player.maxHp()));
        sendProgression(player);
        sendSystemMessage(
                player,
                "[CLASSE] Agora voce e " + target.displayName()
                        + "! (HP Max: " + player.maxHp()
                        + " | Dano: " + computePlayerTotalAttackDamage(player) + ")"
        );
    }

    private void handleForgeWeaponCommand(PlayerEntity player) {
        if (!player.playerClass().canForgeWeapons()) {
            sendSystemMessage(player, "[FORJA] Apenas Ferreiro ou Ferreiro Lendario podem usar /forjar!");
            return;
        }
        if (player.oreBalance() < FORGE_ORE_COST) {
            sendSystemMessage(
                    player,
                    "[FORJA] Precisa de " + FORGE_ORE_COST + " Aco Sombrio para forjar (voce tem "
                            + player.oreBalance() + ")."
            );
            return;
        }

        player.spendOre(FORGE_ORE_COST);
        boolean legendaryClass = player.playerClass() == PlayerClass.FERREIRO_LENDARIO;
        float roll = random.nextFloat();

        String rarity;
        String weaponName;
        int bonusAtk;
        if (roll < (legendaryClass ? 0.10f : 0.04f)) {
            rarity = "LENDARIA";
            weaponName = "Espada de Pagma";
            bonusAtk = 30;
        } else if (roll < (legendaryClass ? 0.32f : 0.18f)) {
            rarity = "EPICA";
            weaponName = "Lamina de Aco Sombrio";
            bonusAtk = 18;
        } else if (roll < (legendaryClass ? 0.70f : 0.50f)) {
            rarity = "RARA";
            weaponName = "Machado Temperado";
            bonusAtk = 10;
        } else {
            rarity = "COMUM";
            weaponName = "Espada de Ferro";
            bonusAtk = 4;
        }

        ForgedWeapon forged = new ForgedWeapon(
                UUID.randomUUID(),
                weaponName,
                rarity,
                bonusAtk,
                player.name(),
                true
        );
        player.setStashedForgedWeapon(forged);
        sendProgression(player);
        sendBackpackStatus(player);

        if ("LENDARIA".equals(rarity)) {
            broadcast(new Packet.ChatMessage(
                    SYSTEM_SENDER,
                    "[DESPERTAR LENDARIO] " + player.name() + " forjou " + weaponName
                            + " (+" + bonusAtk + " ATK)! Use /equipar ou /vender <preco>!"
            ));
        } else {
            sendSystemMessage(
                    player,
                    "[FORJA] Forjou [" + rarity + "] " + weaponName + " (+" + bonusAtk
                            + " ATK)! Use /equipar ou /vender <preco>"
            );
        }
    }

    private void handleEquipWeaponCommand(PlayerEntity player) {
        ForgedWeapon stashed = player.takeStashedForgedWeapon();
        if (stashed == null) {
            sendSystemMessage(player, "[FORJA] Nenhuma arma na mochila. Use /forjar ou /comprar <id>.");
            return;
        }
        ForgedWeapon previous = player.equippedForgedWeapon();
        player.setEquippedForgedWeapon(stashed);
        if (previous != null) {
            player.setStashedForgedWeapon(previous);
        }
        sendProgression(player);
        sendBackpackStatus(player);
        sendSystemMessage(
                player,
                "[FORJA] Equipou [" + stashed.rarity() + "] " + stashed.name()
                        + " (+" + stashed.bonusAttack() + " ATK | Dano Total: "
                        + computePlayerTotalAttackDamage(player) + ")"
        );
    }

    private void handleMarketSellCommand(PlayerEntity player, String priceArg) {
        int effectiveLevel = Math.max(player.combatLevel(), player.miningLevel());
        int minLevel = economy.minMarketSellLevel();
        if (effectiveLevel < minLevel) {
            sendSystemMessage(
                    player,
                    "[MERCADO] Venda bloqueada: precisa de Nv." + minLevel
                            + " (Combate ou Mineracao) para anunciar no Mercado! (Seu nivel: " + effectiveLevel + ")"
            );
            return;
        }
        if (priceArg == null) {
            sendSystemMessage(player, "[MERCADO] Use: /vender <preco_em_aco>");
            return;
        }
        int price;
        try {
            price = Integer.parseInt(priceArg);
        } catch (NumberFormatException e) {
            sendSystemMessage(player, "[MERCADO] Preco invalido. Use um numero inteiro (ex: /vender 15).");
            return;
        }
        if (price < 1 || price > MAX_MARKET_PRICE) {
            sendSystemMessage(player, "[MERCADO] Preco deve estar entre 1 e " + MAX_MARKET_PRICE + " Aco Sombrio.");
            return;
        }

        // Remove atomicamente da mochila antes de listar (anti-duplicacao)
        ForgedWeapon toSell = player.takeStashedForgedWeapon();
        if (toSell == null) {
            sendSystemMessage(player, "[MERCADO] Voce nao tem arma na mochila para vender (/forjar ou Bau Boss).");
            return;
        }

        MarketListing listing = new MarketListing(
                nextMarketListingId++,
                player.entityId(),
                player.name(),
                toSell,
                price
        );
        marketListings.add(listing);
        sendProgression(player);
        sendBackpackStatus(player);

        broadcast(new Packet.ChatMessage(
                SYSTEM_SENDER,
                "[MERCADO] #" + listing.listingId() + " [" + toSell.rarity() + "] " + toSell.name()
                        + " (+" + toSell.bonusAttack() + " ATK) | " + price + " Aco | Vend: " + player.name()
        ));
    }

    private void handleMarketListCommand(PlayerEntity player) {
        sendSystemMessage(player, "[MERCADO_SYNC] Total:" + marketListings.size() + " | MinVendaNv:" + economy.minMarketSellLevel());
        if (marketListings.isEmpty()) {
            sendSystemMessage(player, "[MERCADO] Nenhum item a venda. Jogadores Nv." + economy.minMarketSellLevel() + "+ podem anunciar!");
            return;
        }
        int limit = Math.min(6, marketListings.size());
        for (int i = 0; i < limit; i++) {
            MarketListing m = marketListings.get(i);
            sendSystemMessage(
                    player,
                    "[MERCADO] #" + m.listingId() + " [" + m.weapon().rarity() + "] " + m.weapon().name()
                            + " (+" + m.weapon().bonusAttack() + " ATK) | " + m.priceOre()
                            + " Aco | Vend: " + m.sellerName()
            );
        }
    }

    private void handleMarketBuyCommand(PlayerEntity buyer, String idArg) {
        if (idArg == null) {
            sendSystemMessage(buyer, "[MERCADO] Use: /comprar <id>");
            return;
        }
        int listingId;
        try {
            listingId = Integer.parseInt(idArg);
        } catch (NumberFormatException e) {
            sendSystemMessage(buyer, "[MERCADO] ID invalido.");
            return;
        }

        int foundIdx = -1;
        for (int i = 0; i < marketListings.size(); i++) {
            if (marketListings.get(i).listingId() == listingId) {
                foundIdx = i;
                break;
            }
        }
        if (foundIdx < 0) {
            sendSystemMessage(buyer, "[MERCADO] Anuncio #" + listingId + " nao encontrado ou ja vendido.");
            return;
        }

        MarketListing listing = marketListings.get(foundIdx);
        if (buyer.entityId().equals(listing.sellerId())) {
            sendSystemMessage(buyer, "[MERCADO] Voce nao pode comprar o proprio anuncio.");
            return;
        }
        if (buyer.oreBalance() < listing.priceOre()) {
            sendSystemMessage(
                    buyer,
                    "[MERCADO] Aco Sombrio insuficiente! Precisa de " + listing.priceOre()
                            + " (voce tem " + buyer.oreBalance() + ")."
            );
            return;
        }

        // Execucao atomica: remove anuncio, debita comprador, entrega arma, credita vendedor
        marketListings.remove(foundIdx);
        buyer.spendOre(listing.priceOre());
        ForgedWeapon previous = buyer.equippedForgedWeapon();
        buyer.setEquippedForgedWeapon(listing.weapon());
        if (previous != null) {
            buyer.setStashedForgedWeapon(previous);
        }
        sendProgression(buyer);

        PlayerEntity onlineSeller = playersById.get(listing.sellerId());
        if (onlineSeller != null) {
            onlineSeller.addOre(listing.priceOre());
            sendProgression(onlineSeller);
            sendSystemMessage(
                    onlineSeller,
                    "[MERCADO] Vendeu " + listing.weapon().name() + " para " + buyer.name()
                            + "! +" + listing.priceOre() + " Aco Sombrio!"
            );
        } else {
            // Credita vendedor offline diretamente no save persistido
            Optional<PlayerSaveData> offlineSave = playerRepository.loadByName(listing.sellerName());
            if (offlineSave.isPresent()) {
                PlayerSaveData old = offlineSave.get();
                PlayerSaveData credited = new PlayerSaveData(
                        old.schemaVersion(), old.entityId(), old.weaponId(), old.name(),
                        old.state(), old.sealable(), old.playerClass(),
                        old.combatLevel(), old.combatKills(), old.miningLevel(), old.miningCount(),
                        old.oreBalance() + listing.priceOre(),
                        old.weaponRefineLevel(), old.equippedForgedWeapon(), old.stashedForgedWeapon(),
                        old.unlockedSkillIds()
                );
                playerRepository.saveAsync(credited);
            }
        }

        broadcast(new Packet.ChatMessage(
                SYSTEM_SENDER,
                "[MERCADO] " + buyer.name() + " comprou [" + listing.weapon().rarity() + "] "
                        + listing.weapon().name() + " (+" + listing.weapon().bonusAttack() + " ATK) por "
                        + listing.priceOre() + " Aco!"
        ));
    }

    private void handleAttack(ServerCommand.Attack attack) {
        PlayerEntity attacker = playersBySession.get(attack.sessionId());
        if (attacker == null || !attacker.isActive() || !attacker.isAlive()) {
            return;
        }

        // Anti-skill-hack: valida se a skill existe e se foi despertada pelo jogador
        SkillDefinition skill = skillCatalog.findById(attack.skillId());
        if (skill == null || !attacker.hasSkill(skill.skillId())) {
            return;
        }
        if (attacker.skillCooldownTicks(skill.skillId()) > 0) {
            return;
        }

        // PvP desabilitado na zona inicial MVP: apenas mobs vivos e ACTIVE podem ser atacados
        MobEntity target = mobsById.get(attack.targetEntityId());
        if (target == null || !target.isActive() || target.aiState() == MobAiState.DEAD || target.hp() <= 0) {
            return;
        }

        float dx = target.x() - attacker.x();
        float dz = target.z() - attacker.z();
        float distSq = (dx * dx) + (dz * dz);
        float maxRangeSq = skill.range() * skill.range();
        if (distSq > maxRangeSq) {
            // Anti-reach hack: alvo fora do alcance da skill
            return;
        }

        if (distSq > POSITION_EPSILON_SQ) {
            attacker.setYaw((float) Math.atan2(dx, dz));
            broadcast(new Packet.EntityPosition(
                    attacker.entityId(),
                    attacker.x(),
                    attacker.y(),
                    attacker.z(),
                    attacker.yaw()
            ));
        }

        attacker.setSkillCooldownTicks(skill.skillId(), msToTicks(skill.cooldownMs()));

        CombatStats attackerStats = computePlayerCombatStats(attacker);
        CombatStats targetStats = computeMobCombatStats(target);
        CombatResolver.Outcome outcome = CombatResolver.resolve(
                attackerStats,
                targetStats,
                skill.damageMultiplier(),
                random
        );

        int damage = outcome.damage();
        int remainingHp = outcome.hit() ? Math.max(0, target.hp() - damage) : target.hp();
        if (outcome.hit()) {
            target.setHp(remainingHp);
        } else {
            sendSystemMessage(
                    attacker,
                    "[COMBATE] ESQUIVA! " + target.name() + " desviou (ACC "
                            + attackerStats.accuracy() + " vs EVA " + targetStats.evasion() + ")"
            );
        }

        broadcast(new Packet.CombatHit(
                attacker.entityId(),
                target.entityId(),
                skill.skillId(),
                damage,
                remainingHp
        ));
        if (outcome.hit()) {
            broadcast(new Packet.EntityVitals(target.entityId(), remainingHp, target.maxHp()));
        }

        if (remainingHp <= 0) {
            enterDeadState(target);
            rewardMobKill(attacker, target);
        } else if (target.aiState() == MobAiState.IDLE || target.aiState() == MobAiState.PATROL) {
            target.setTargetPlayerId(attacker.entityId());
            target.setAiState(MobAiState.CHASE);
        }
    }

    private void rewardMobKill(PlayerEntity killer, MobEntity killedMob) {
        boolean leveledUp = killer.recordMobKill(economy.killsPerCombatLevel());
        int oreDrop = killedMob.isBoss()
                ? Math.max(3, economy.oreDropOnMobKill() * 3)
                : economy.oreDropOnMobKill();
        if (oreDrop > 0) {
            killer.addOre(oreDrop);
        }

        if (leveledUp) {
            broadcast(new Packet.EntityVitals(killer.entityId(), killer.hp(), killer.maxHp()));
            sendSystemMessage(
                    killer,
                    "Maestria de Combate subiu para Nv." + killer.combatLevel()
                            + "! (+20 HP Max: " + killer.maxHp() + ")"
            );
        }
        if (oreDrop > 0) {
            sendSystemMessage(killer, killedMob.name() + " dropou +" + oreDrop + " Aco Sombrio (Total: " + killer.oreBalance() + ")");
        }

        if (killedMob.isBoss()) {
            spawnBossChest(killedMob, killer);
        } else if (skillCatalog.awakenChanceOnKill() > 0.0f || skillCatalog.guaranteeFirstAwaken()) {
            SkillDefinition awakened = tryAwakenSkillOnKill(killer);
            if (awakened != null) {
                int hotkey = killer.unlockedSkillCount();
                sendSystemMessage(
                        killer,
                        "[DESPERTAR " + awakened.rarity() + "] Nova skill: " + awakened.displayName()
                                + " (Tecla " + hotkey + ")"
                );
            }
        }

        sendProgression(killer);
    }

    private void spawnBossChest(MobEntity killedBoss, PlayerEntity killer) {
        UUID chestId = UUID.randomUUID();
        String chestName = "Bau do " + killedBoss.name();
        if (chestName.length() > Packet.MAX_NAME_BYTES) {
            chestName = "Bau do World Boss";
        }
        WorldObjectEntity chest = new WorldObjectEntity(
                chestId,
                "boss_chest_" + currentTick,
                EntityType.RESOURCE_NODE,
                chestName,
                ROLE_BOSS_CHEST,
                false,
                bounds.clampX(killedBoss.x()),
                groundY,
                bounds.clampZ(killedBoss.z()),
                0.0f,
                BOSS_CHEST_LIFETIME_TICKS
        );
        worldObjects.add(chest);
        worldObjectsById.put(chestId, chest);

        broadcast(new Packet.EntitySpawn(
                chest.entityId(),
                chest.entityType(),
                chest.displayName(),
                chest.x(),
                chest.y(),
                chest.z(),
                chest.yaw(),
                chest.state()
        ));
        broadcast(new Packet.ChatMessage(
                SYSTEM_SENDER,
                "[WORLD BOSS] " + killedBoss.name() + " derrotado por " + killer.name()
                        + "! Abra o Bau no chao [E]!"
        ));
    }

    private SkillDefinition tryAwakenSkillOnKill(PlayerEntity player) {
        boolean guaranteedFirst = skillCatalog.guaranteeFirstAwaken() && player.unlockedSkillCount() == 1;
        if (!guaranteedFirst && random.nextFloat() >= skillCatalog.awakenChanceOnKill()) {
            return null;
        }
        return rollWeightedLockedSkill(player);
    }

    private SkillDefinition rollWeightedLockedSkill(PlayerEntity player) {
        List<SkillDefinition> allSkills = skillCatalog.skills();
        int totalWeight = 0;
        for (int i = 0; i < allSkills.size(); i++) {
            SkillDefinition def = allSkills.get(i);
            if (!player.hasSkill(def.skillId()) && def.awakenWeight() > 0) {
                totalWeight += def.awakenWeight();
            }
        }
        if (totalWeight <= 0) {
            return null;
        }

        int roll = random.nextInt(totalWeight);
        int acc = 0;
        for (int i = 0; i < allSkills.size(); i++) {
            SkillDefinition def = allSkills.get(i);
            if (!player.hasSkill(def.skillId()) && def.awakenWeight() > 0) {
                acc += def.awakenWeight();
                if (roll < acc) {
                    player.unlockSkill(def.skillId());
                    return def;
                }
            }
        }
        return null;
    }

    private void handleInteract(ServerCommand.Interact interact) {
        PlayerEntity player = playersBySession.get(interact.sessionId());
        if (player == null || !player.isActive() || !player.isAlive()) {
            return;
        }

        // Interagir consigo mesmo (tecla Q) aciona Pocao de Vida / Cura autoritativa
        if (interact.targetEntityId().equals(player.entityId())) {
            handleSelfHeal(player);
            return;
        }

        if (player.interactCooldownTicks() > 0) {
            return;
        }

        WorldObjectEntity target = worldObjectsById.get(interact.targetEntityId());
        if (target == null || !target.isActive()) {
            return;
        }

        float dx = target.x() - player.x();
        float dz = target.z() - player.z();
        float distSq = (dx * dx) + (dz * dz);

        if (target.entityType() == EntityType.RESOURCE_NODE && ROLE_BOSS_CHEST.equals(target.role())) {
            if (distSq > BOSS_CHEST_RANGE_SQ) {
                return;
            }
            handleBossChestOpen(player, target, dx, dz, distSq);
        } else if (target.entityType() == EntityType.RESOURCE_NODE) {
            if (distSq > miningRangeSq) {
                return;
            }
            handleMining(player, target, dx, dz, distSq);
        } else if (target.entityType() == EntityType.NPC && "BLACKSMITH".equals(target.role())) {
            if (distSq > blacksmithRangeSq) {
                return;
            }
            handleBlacksmithRefine(player, dx, dz, distSq);
        }
    }

    private void handleSelfHeal(PlayerEntity player) {
        if (player.healCooldownTicks() > 0 || player.hp() >= player.maxHp()) {
            return;
        }
        int healed = player.heal(SELF_HEAL_AMOUNT);
        if (healed <= 0) {
            return;
        }
        player.setHealCooldownTicks(selfHealCooldownTicks);
        broadcast(new Packet.EntityVitals(player.entityId(), player.hp(), player.maxHp()));
        sendSystemMessage(
                player,
                "[CURA] Pocao de Vida! +" + healed + " HP (" + player.hp() + "/" + player.maxHp() + ")"
        );
    }

    private void handleBossChestOpen(PlayerEntity player, WorldObjectEntity chest, float dx, float dz, float distSq) {
        faceTarget(player, dx, dz, distSq);
        player.setInteractCooldownTicks(refineCooldownTicks);

        // Consome o bau atomicamente antes do sorteio para impedir abertura dupla/duplicacao
        WorldObjectEntity removed = worldObjectsById.remove(chest.entityId());
        if (removed == null) {
            return;
        }
        worldObjects.remove(removed);
        broadcast(new Packet.EntityDespawn(chest.entityId()));

        float roll = random.nextFloat();
        float skillChance = skillCatalog.bossChestSkillChance();

        if (roll < skillChance) {
            SkillDefinition awakened = rollWeightedLockedSkill(player);
            if (awakened != null) {
                player.addOre(5);
                int hotkey = player.unlockedSkillCount();
                sendProgression(player);
                broadcast(new Packet.ChatMessage(
                        SYSTEM_SENDER,
                        "[DESPERTAR " + awakened.rarity() + "] " + player.name()
                                + " abriu o Bau e despertou " + awakened.displayName()
                                + " (Tecla " + hotkey + ") +5 Aco!"
                ));
            } else {
                player.addOre(18);
                sendProgression(player);
                sendSystemMessage(
                        player,
                        "[BAU BOSS] Tomo de Skill repetido convertido em +18 Aco Sombrio (Total: "
                                + player.oreBalance() + ")"
                );
            }
        } else if (roll < skillChance + 0.34f) {
            player.addOre(12);
            sendProgression(player);
            sendSystemMessage(
                    player,
                    "[BAU BOSS] Bolsa de Aco Sombrio! Voce ganhou +12 Aco Sombrio (Total: "
                            + player.oreBalance() + ")"
            );
        } else if (roll < skillChance + 0.59f) {
            if (player.weaponRefineLevel() < 5) {
                int newLevel = player.weaponRefineLevel() + 1;
                player.setWeaponRefineLevel(newLevel);
                sendProgression(player);
                sendSystemMessage(
                        player,
                        "[BAU BOSS] Pergaminho de Forja Abencoado! Arma evoluiu gratis para +" + newLevel
                                + " (Dano: " + computePlayerTotalAttackDamage(player) + ")"
                );
            } else {
                player.addOre(10);
                sendProgression(player);
                sendSystemMessage(
                        player,
                        "[BAU BOSS] Pergaminho convertido em +10 Aco Sombrio (Total: "
                                + player.oreBalance() + ")"
                );
            }
        } else {
            boolean lvl1 = player.recordMobKill(economy.killsPerCombatLevel());
            boolean lvl2 = player.recordMobKill(economy.killsPerCombatLevel());
            player.addOre(6);
            ForgedWeapon bossDrop = new ForgedWeapon(
                    UUID.randomUUID(),
                    "Clava do Rei Goblin",
                    "RARA",
                    12,
                    "World Boss",
                    true
            );
            player.setStashedForgedWeapon(bossDrop);
            sendProgression(player);
            sendBackpackStatus(player);
            sendSystemMessage(
                    player,
                    "[BAU BOSS] Clava do Rei Goblin (+12 ATK) +6 Aco! Abra [I] para equipar ou vender!"
            );
            if (lvl1 || lvl2) {
                broadcast(new Packet.EntityVitals(player.entityId(), player.hp(), player.maxHp()));
                sendSystemMessage(player, "Maestria de Combate subiu para Nv." + player.combatLevel() + "!");
            }
        }
    }

    private void handleMining(PlayerEntity player, WorldObjectEntity oreNode, float dx, float dz, float distSq) {
        faceTarget(player, dx, dz, distSq);
        player.setInteractCooldownTicks(miningCooldownTicks);

        int yield = economy.baseOreYield() + (player.miningLevel() - 1) + player.playerClass().bonusOreYield();
        boolean miningLeveledUp = player.recordMining(yield, economy.oresPerMiningLevel());

        sendProgression(player);
        sendSystemMessage(
                player,
                "[MINERACAO] +" + yield + " " + oreNode.displayName()
                        + " (Total: " + player.oreBalance() + " | Miner. Nv." + player.miningLevel() + ")"
        );
        if (miningLeveledUp) {
            sendSystemMessage(player, "Maestria de Mineracao subiu para Nv." + player.miningLevel() + "! (+1 minerio por coleta)");
        }
    }

    private void handleBlacksmithRefine(PlayerEntity player, float dx, float dz, float distSq) {
        faceTarget(player, dx, dz, distSq);
        int currentLevel = player.weaponRefineLevel();
        int cost = computeRefineOreCost(currentLevel);

        if (player.oreBalance() < cost) {
            player.setInteractCooldownTicks(refineCooldownTicks);
            sendSystemMessage(
                    player,
                    "[FERREIRO] Precisa de " + cost + " Aco Sombrio para refinar +" + (currentLevel + 1)
                            + " (voce tem " + player.oreBalance() + ")."
            );
            return;
        }

        player.spendOre(cost);
        player.setInteractCooldownTicks(refineCooldownTicks);

        int nextLevel = currentLevel + 1;
        float baseChance = refineSuccessChance(nextLevel);
        float maxCap = (nextLevel >= 5) ? 0.95f : 1.0f;
        float successChance = Math.min(maxCap, baseChance + player.playerClass().refineSuccessBonus());
        float roll = random.nextFloat();

        if (roll < successChance) {
            player.setWeaponRefineLevel(nextLevel);
            sendProgression(player);
            sendSystemMessage(
                    player,
                    "[FERREIRO] Sucesso! Arma refinada para +" + nextLevel
                            + " (Dano base: " + computePlayerTotalAttackDamage(player) + ")"
            );
        } else if (nextLevel >= 5) {
            // Risco real de quebra em niveis altos (+5+): volta para arma +0 (resource sink!)
            player.setWeaponRefineLevel(0);
            sendProgression(player);
            sendSystemMessage(
                    player,
                    "[FERREIRO] A arma QUEBROU ao tentar +" + nextLevel + "! Voltou para +0."
            );
        } else if (nextLevel == 4) {
            player.setWeaponRefineLevel(2);
            sendProgression(player);
            sendSystemMessage(
                    player,
                    "[FERREIRO] Falha ao tentar +4! A arma regrediu para +2."
            );
        } else {
            sendProgression(player);
            sendSystemMessage(
                    player,
                    "[FERREIRO] Falha ao tentar +" + nextLevel + ". A arma permaneceu em +" + currentLevel + "."
            );
        }
    }

    private static float refineSuccessChance(int targetLevel) {
        return switch (targetLevel) {
            case 1, 2 -> 1.0f;
            case 3 -> 0.85f;
            case 4 -> 0.65f;
            case 5 -> 0.45f;
            default -> 0.30f;
        };
    }

    private void faceTarget(PlayerEntity player, float dx, float dz, float distSq) {
        if (distSq > POSITION_EPSILON_SQ) {
            player.setYaw((float) Math.atan2(dx, dz));
            broadcast(new Packet.EntityPosition(
                    player.entityId(),
                    player.x(),
                    player.y(),
                    player.z(),
                    player.yaw()
            ));
        }
    }

    private void sendProgression(PlayerEntity player) {
        playerRepository.saveAsync(player.toSaveData());
        player.sender().send(new Packet.PlayerProgression(
                player.combatLevel(),
                player.combatKills(),
                player.miningLevel(),
                player.miningCount(),
                player.oreBalance(),
                player.weaponRefineLevel(),
                computePlayerTotalAttackDamage(player),
                player.unlockedSkillIdsSnapshot()
        ));
    }

    private void sendSystemMessage(PlayerEntity player, String message) {
        player.sender().send(new Packet.ChatMessage(SYSTEM_SENDER, message));
    }

    private void handleDisconnect(ServerCommand.Disconnect disconnect) {
        PlayerEntity removed = playersBySession.remove(disconnect.sessionId());
        if (removed == null) {
            return;
        }
        playerRepository.saveAsync(removed.toSaveData());
        playersById.remove(removed.entityId());
        players.remove(removed);
        broadcast(new Packet.EntityDespawn(removed.entityId()));
    }

    private void handleUpdatePlayerState(ServerCommand.UpdatePlayerState update) {
        PlayerEntity player = playersById.get(update.playerId());
        if (player != null) {
            player.setState(update.newState());
            playerRepository.saveAsync(player.toSaveData());
        }
    }

    private void updatePlayers() {
        for (int i = 0; i < players.size(); i++) {
            PlayerEntity player = players.get(i);
            if (!player.isActive() || !player.isAlive()) {
                continue;
            }

            // Regeneracao passiva de HP (1 pulso/segundo: rapida na Vila Segura, suave fora de combate)
            if (player.hp() < player.maxHp() && player.advanceRegenPulse(tickRateHz)) {
                float vdx = player.x() - VILLAGE_SAFE_CENTER_X;
                float vdz = player.z() - VILLAGE_SAFE_CENTER_Z;
                boolean inVillage = ((vdx * vdx) + (vdz * vdz)) <= VILLAGE_SAFE_RADIUS_SQ;
                int regen = 0;
                if (inVillage) {
                    regen = VILLAGE_REGEN_PER_SEC;
                } else if (player.ticksSinceLastDamage() >= OUT_OF_COMBAT_TICKS) {
                    regen = FIELD_REGEN_PER_SEC;
                }
                if (regen > 0 && player.heal(regen) > 0) {
                    broadcast(new Packet.EntityVitals(player.entityId(), player.hp(), player.maxHp()));
                }
            }

            if (!player.hasPendingMove()) {
                continue;
            }

            float dx = player.pendingTargetX() - player.x();
            float dz = player.pendingTargetZ() - player.z();
            float distSq = (dx * dx) + (dz * dz);

            if (distSq <= POSITION_EPSILON_SQ) {
                player.clearPendingMove();
                continue;
            }

            float dist = (float) Math.sqrt(distSq);
            float nextX;
            float nextZ;
            if (dist <= maxPlayerStepPerTick) {
                nextX = player.pendingTargetX();
                nextZ = player.pendingTargetZ();
                player.clearPendingMove();
            } else {
                float scale = maxPlayerStepPerTick / dist;
                nextX = bounds.clampX(player.x() + (dx * scale));
                nextZ = bounds.clampZ(player.z() + (dz * scale));
            }

            float yaw = (float) Math.atan2(dx, dz);
            player.setPosition(nextX, groundY, nextZ, yaw);

            broadcast(new Packet.EntityPosition(
                    player.entityId(),
                    player.x(),
                    player.y(),
                    player.z(),
                    player.yaw()
            ));
        }
    }

    private void updateMobs() {
        for (int i = 0; i < mobs.size(); i++) {
            MobEntity mob = mobs.get(i);
            if (!mob.isActive()) {
                continue;
            }
            tickMob(mob);
        }
    }

    private void tickMob(MobEntity mob) {
        MobTemplateConfig template = mob.template();

        if (mob.hp() <= 0 && mob.aiState() != MobAiState.DEAD) {
            enterDeadState(mob);
            return;
        }

        switch (mob.aiState()) {
            case IDLE -> tickMobIdle(mob, template);
            case PATROL -> tickMobPatrol(mob, template);
            case CHASE -> tickMobChase(mob, template);
            case ATTACK -> tickMobAttack(mob, template);
            case RETURN -> tickMobReturn(mob, template);
            case DEAD -> tickMobDead(mob);
        }
    }

    private void tickMobIdle(MobEntity mob, MobTemplateConfig template) {
        PlayerEntity aggroTarget = findNearestActivePlayer(mob.x(), mob.z(), template.aggroRadius());
        if (aggroTarget != null) {
            mob.setTargetPlayerId(aggroTarget.entityId());
            mob.setAiState(MobAiState.CHASE);
            return;
        }

        if (mob.decrementIdleTicks() <= 0) {
            pickPatrolWaypoint(mob, template);
            mob.setAiState(MobAiState.PATROL);
        }
    }

    private void tickMobPatrol(MobEntity mob, MobTemplateConfig template) {
        PlayerEntity aggroTarget = findNearestActivePlayer(mob.x(), mob.z(), template.aggroRadius());
        if (aggroTarget != null) {
            mob.setTargetPlayerId(aggroTarget.entityId());
            mob.setAiState(MobAiState.CHASE);
            return;
        }

        float step = template.moveSpeed() * fixedDeltaSeconds;
        boolean reached = stepMobToward(mob, mob.waypointX(), mob.waypointZ(), step, template.waypointTolerance());
        if (reached) {
            mob.setIdleTicksRemaining(randomPauseTicks(template));
            mob.setAiState(MobAiState.IDLE);
        }
    }

    private void tickMobChase(MobEntity mob, MobTemplateConfig template) {
        PlayerEntity target = resolveValidTarget(mob);
        float leashSq = template.leashRadius() * template.leashRadius();
        if (target == null || mob.distanceSquaredToSpawn() > leashSq) {
            mob.clearTarget();
            mob.setAiState(MobAiState.RETURN);
            return;
        }

        float dx = target.x() - mob.x();
        float dz = target.z() - mob.z();
        float distSq = (dx * dx) + (dz * dz);
        float attackRangeSq = template.attackRange() * template.attackRange();

        if (distSq <= attackRangeSq) {
            mob.setYaw((float) Math.atan2(dx, dz));
            mob.setAiState(MobAiState.ATTACK);
            return;
        }

        float step = template.chaseSpeed() * fixedDeltaSeconds;
        stepMobToward(mob, target.x(), target.z(), step, template.attackRange());
    }

    private void tickMobAttack(MobEntity mob, MobTemplateConfig template) {
        PlayerEntity target = resolveValidTarget(mob);
        float leashSq = template.leashRadius() * template.leashRadius();
        if (target == null || mob.distanceSquaredToSpawn() > leashSq) {
            mob.clearTarget();
            mob.setAiState(MobAiState.RETURN);
            return;
        }

        float dx = target.x() - mob.x();
        float dz = target.z() - mob.z();
        float distSq = (dx * dx) + (dz * dz);
        float attackRangeSq = template.attackRange() * template.attackRange();

        if (distSq > attackRangeSq) {
            mob.setAiState(MobAiState.CHASE);
            return;
        }

        mob.setYaw((float) Math.atan2(dx, dz));
        if (mob.attackCooldownTicks() <= 0) {
            CombatStats mobStats = computeMobCombatStats(mob);
            CombatStats playerStats = computePlayerCombatStats(target);
            CombatResolver.Outcome outcome = CombatResolver.resolve(mobStats, playerStats, 1.0f, random);
            int damage = outcome.damage();
            int remainingHp = outcome.hit() ? Math.max(0, target.hp() - damage) : target.hp();
            if (outcome.hit()) {
                target.setHp(remainingHp);
                target.markDamaged();
            }
            mob.setAttackCooldownTicks(msToTicks(template.attackCooldownMs()));

            broadcast(new Packet.CombatHit(
                    mob.entityId(),
                    target.entityId(),
                    BASIC_ATTACK_SKILL_ID,
                    damage,
                    remainingHp
            ));
            if (outcome.hit()) {
                broadcast(new Packet.EntityVitals(target.entityId(), remainingHp, target.maxHp()));
            }

            if (remainingHp <= 0) {
                respawnPlayerAtStarterPlaza(target);
                mob.clearTarget();
                mob.setAiState(MobAiState.RETURN);
            }
        } else {
            mob.decrementAttackCooldown();
        }
    }

    private void respawnPlayerAtStarterPlaza(PlayerEntity player) {
        PositionConfig spawn = config.playerDefaults().spawnPoint();
        float spawnX = bounds.clampX(spawn.x());
        float spawnZ = bounds.clampZ(spawn.z());
        player.clearPendingMove();
        player.resetCombatCooldowns();
        player.restoreFullHp();
        player.setPosition(spawnX, groundY, spawnZ, spawn.yaw());

        broadcast(new Packet.EntityPosition(
                player.entityId(),
                player.x(),
                player.y(),
                player.z(),
                player.yaw()
        ));
        broadcast(new Packet.EntityVitals(player.entityId(), player.hp(), player.maxHp()));
    }

    private void tickMobReturn(MobEntity mob, MobTemplateConfig template) {
        float step = template.returnSpeed() * fixedDeltaSeconds;
        boolean reached = stepMobToward(mob, mob.spawnX(), mob.spawnZ(), step, template.waypointTolerance());
        if (reached) {
            boolean hpChanged = mob.hp() < mob.maxHp();
            mob.restoreFullHp();
            mob.setIdleTicksRemaining(randomPauseTicks(template));
            mob.setAiState(MobAiState.IDLE);
            if (hpChanged) {
                broadcast(new Packet.EntityVitals(mob.entityId(), mob.hp(), mob.maxHp()));
            }
        }
    }

    private void tickMobDead(MobEntity mob) {
        if (mob.decrementRespawnTicks() <= 0) {
            mob.restoreFullHp();
            mob.clearTarget();
            mob.setAttackCooldownTicks(0);
            mob.setPosition(mob.spawnX(), mob.spawnY(), mob.spawnZ(), mob.spawnYaw());
            mob.setState(EntityState.ACTIVE);
            mob.setIdleTicksRemaining(randomPauseTicks(mob.template()));
            mob.setAiState(MobAiState.IDLE);

            broadcast(new Packet.EntitySpawn(
                    mob.entityId(),
                    mob.entityType(),
                    mob.name(),
                    mob.x(),
                    mob.y(),
                    mob.z(),
                    mob.yaw(),
                    mob.state()
            ));
            broadcast(new Packet.EntityVitals(mob.entityId(), mob.hp(), mob.maxHp()));
            if (mob.isBoss()) {
                broadcast(new Packet.ChatMessage(
                        SYSTEM_SENDER,
                        "[WORLD BOSS] " + mob.name() + " reapareceu na Arena do Chefe!"
                ));
            }
        }
    }

    private void enterDeadState(MobEntity mob) {
        mob.clearTarget();
        mob.setAiState(MobAiState.DEAD);
        mob.setRespawnTicksRemaining(mob.template().respawnSeconds() * tickRateHz);
        broadcast(new Packet.EntityDespawn(mob.entityId()));
    }

    private boolean stepMobToward(MobEntity mob, float targetX, float targetZ, float maxStep, float tolerance) {
        float dx = targetX - mob.x();
        float dz = targetZ - mob.z();
        float distSq = (dx * dx) + (dz * dz);
        float toleranceSq = tolerance * tolerance;

        if (distSq <= toleranceSq) {
            return true;
        }

        float dist = (float) Math.sqrt(distSq);
        float nextX;
        float nextZ;
        boolean reached;
        if (dist <= maxStep) {
            nextX = bounds.clampX(targetX);
            nextZ = bounds.clampZ(targetZ);
            reached = true;
        } else {
            float scale = maxStep / dist;
            nextX = bounds.clampX(mob.x() + (dx * scale));
            nextZ = bounds.clampZ(mob.z() + (dz * scale));
            float remDx = targetX - nextX;
            float remDz = targetZ - nextZ;
            reached = ((remDx * remDx) + (remDz * remDz)) <= toleranceSq;
        }

        float yaw = (float) Math.atan2(dx, dz);
        mob.setPosition(nextX, groundY, nextZ, yaw);

        broadcast(new Packet.EntityPosition(
                mob.entityId(),
                mob.x(),
                mob.y(),
                mob.z(),
                mob.yaw()
        ));
        return reached;
    }

    private PlayerEntity resolveValidTarget(MobEntity mob) {
        UUID targetId = mob.targetPlayerId();
        if (targetId == null) {
            return null;
        }
        PlayerEntity target = playersById.get(targetId);
        if (target == null || !target.isActive() || !target.isAlive()) {
            return null;
        }
        return target;
    }

    private PlayerEntity findNearestActivePlayer(float originX, float originZ, float radius) {
        if (radius <= 0.0f || players.isEmpty()) {
            return null;
        }
        float bestDistSq = radius * radius;
        PlayerEntity nearest = null;
        for (int i = 0; i < players.size(); i++) {
            PlayerEntity candidate = players.get(i);
            if (!candidate.isActive() || !candidate.isAlive()) {
                continue;
            }
            float dx = candidate.x() - originX;
            float dz = candidate.z() - originZ;
            float distSq = (dx * dx) + (dz * dz);
            if (distSq <= bestDistSq) {
                bestDistSq = distSq;
                nearest = candidate;
            }
        }
        return nearest;
    }

    private void pickPatrolWaypoint(MobEntity mob, MobTemplateConfig template) {
        float patrolRadius = template.patrolRadius();
        if (patrolRadius <= 0.0f) {
            mob.setWaypoint(mob.spawnX(), mob.spawnZ());
            return;
        }
        float angle = random.nextFloat() * TWO_PI;
        float distance = (float) Math.sqrt(random.nextFloat()) * patrolRadius;
        float targetX = bounds.clampX(mob.spawnX() + ((float) Math.cos(angle) * distance));
        float targetZ = bounds.clampZ(mob.spawnZ() + ((float) Math.sin(angle) * distance));
        mob.setWaypoint(targetX, targetZ);
    }

    private int randomPauseTicks(MobTemplateConfig template) {
        int minTicks = msToTicks(template.patrolPauseMinMs());
        int maxTicks = msToTicks(template.patrolPauseMaxMs());
        if (maxTicks <= minTicks) {
            return minTicks;
        }
        return minTicks + random.nextInt((maxTicks - minTicks) + 1);
    }

    private int msToTicks(int milliseconds) {
        return Math.max(1, Math.round((milliseconds * tickRateHz) / 1000.0f));
    }

    private void broadcast(Packet packet) {
        for (int i = 0; i < players.size(); i++) {
            players.get(i).sender().send(packet);
        }
    }
}
