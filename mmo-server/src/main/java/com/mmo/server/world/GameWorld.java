package com.mmo.server.world;

import com.mmo.server.config.WorldConfig;
import com.mmo.server.config.WorldConfig.MobTemplateConfig;
import com.mmo.server.config.WorldConfig.PositionConfig;
import com.mmo.server.config.WorldConfig.SpawnConfig;
import com.mmo.server.config.WorldConfig.WorldBounds;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.protocol.Packet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
    private static final float POSITION_EPSILON_SQ = 1e-6f;
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private final WorldConfig config;
    private final Random random;
    private final int tickRateHz;
    private final float fixedDeltaSeconds;
    private final float groundY;
    private final WorldBounds bounds;
    private final float maxPlayerStepPerTick;
    private final float playerAttackRangeSq;
    private final int playerAttackDamage;
    private final int playerAttackCooldownTicks;

    private final ConcurrentLinkedQueue<ServerCommand> commandQueue = new ConcurrentLinkedQueue<>();
    private final List<PlayerEntity> players = new ArrayList<>();
    private final Map<UUID, PlayerEntity> playersBySession = new HashMap<>();
    private final Map<UUID, PlayerEntity> playersById = new HashMap<>();
    private final List<MobEntity> mobs = new ArrayList<>();
    private final Map<UUID, MobEntity> mobsById = new HashMap<>();

    private long currentTick = 0L;

    public GameWorld(WorldConfig config) {
        this(config, new Random());
    }

    public GameWorld(WorldConfig config, Random random) {
        this.config = Objects.requireNonNull(config, "config");
        this.random = Objects.requireNonNull(random, "random");
        this.tickRateHz = config.world().tickRateHz();
        this.fixedDeltaSeconds = 1.0f / tickRateHz;
        this.groundY = config.world().groundY();
        this.bounds = config.world().bounds();
        this.maxPlayerStepPerTick = config.playerDefaults().moveSpeed()
                * fixedDeltaSeconds
                * config.playerDefaults().maxAllowedSpeedMultiplier();
        this.playerAttackRangeSq = config.playerDefaults().attackRange() * config.playerDefaults().attackRange();
        this.playerAttackDamage = config.playerDefaults().attackDamage();
        this.playerAttackCooldownTicks = msToTicks(config.playerDefaults().attackCooldownMs());

        spawnInitialMobs();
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

    public PlayerEntity findPlayerById(UUID playerId) {
        return playersById.get(playerId);
    }

    public PlayerEntity findPlayerBySession(UUID sessionId) {
        return playersBySession.get(sessionId);
    }

    public MobEntity findMobById(UUID mobId) {
        return mobsById.get(mobId);
    }

    private void decrementPlayerCooldowns() {
        for (int i = 0; i < players.size(); i++) {
            players.get(i).decrementAttackCooldown();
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

        UUID playerId = login.requestedPlayerId() != null ? login.requestedPlayerId() : UUID.randomUUID();
        if (playersById.containsKey(playerId)) {
            login.sender().close();
            return;
        }

        WorldConfig.PlayerDefaults defaults = config.playerDefaults();
        PositionConfig spawn = defaults.spawnPoint();
        float spawnX = bounds.clampX(spawn.x());
        float spawnZ = bounds.clampZ(spawn.z());

        PlayerEntity player = new PlayerEntity(
                playerId,
                login.clientName(),
                login.sender(),
                login.initialState(),
                defaults.level(),
                defaults.maxHp(),
                defaults.sealable(),
                spawnX,
                groundY,
                spawnZ,
                spawn.yaw()
        );

        players.add(player);
        playersBySession.put(login.sessionId(), player);
        playersById.put(playerId, player);

        // 1. Confirma login do novo jogador com seu UUID, tick e HP inicial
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

        // 2. Envia entidades ja presentes no mundo (outros jogadores + mobs vivos) com seus HP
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
        // Nome do remetente sempre autoritativo a partir da sessao autenticada
        broadcast(new Packet.ChatMessage(player.name(), chat.message()));
    }

    private void handleAttack(ServerCommand.Attack attack) {
        if (attack.skillId() != BASIC_ATTACK_SKILL_ID) {
            return;
        }
        PlayerEntity attacker = playersBySession.get(attack.sessionId());
        if (attacker == null || !attacker.isActive() || !attacker.isAlive()) {
            return;
        }
        if (attacker.attackCooldownTicks() > 0) {
            // Anti-attack-speed hack: rejeita golpes durante cooldown autoritativo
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
        if (distSq > playerAttackRangeSq) {
            // Anti-reach hack: alvo fora do alcance corpo-a-corpo
            return;
        }

        // Orienta o atacante para o alvo e inicia cooldown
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
        attacker.setAttackCooldownTicks(playerAttackCooldownTicks);

        int remainingHp = Math.max(0, target.hp() - playerAttackDamage);
        target.setHp(remainingHp);

        broadcast(new Packet.CombatHit(
                attacker.entityId(),
                target.entityId(),
                attack.skillId(),
                playerAttackDamage,
                remainingHp
        ));
        broadcast(new Packet.EntityVitals(target.entityId(), remainingHp, target.maxHp()));

        if (remainingHp <= 0) {
            enterDeadState(target);
        } else if (target.aiState() == MobAiState.IDLE || target.aiState() == MobAiState.PATROL) {
            // Mob revida entrando em CHASE contra quem o atacou
            target.setTargetPlayerId(attacker.entityId());
            target.setAiState(MobAiState.CHASE);
        }
    }

    private void handleDisconnect(ServerCommand.Disconnect disconnect) {
        PlayerEntity removed = playersBySession.remove(disconnect.sessionId());
        if (removed == null) {
            return;
        }
        playersById.remove(removed.entityId());
        players.remove(removed);
        broadcast(new Packet.EntityDespawn(removed.entityId()));
    }

    private void handleUpdatePlayerState(ServerCommand.UpdatePlayerState update) {
        PlayerEntity player = playersById.get(update.playerId());
        if (player != null) {
            player.setState(update.newState());
        }
    }

    private void updatePlayers() {
        for (int i = 0; i < players.size(); i++) {
            PlayerEntity player = players.get(i);
            if (!player.isActive() || !player.isAlive() || !player.hasPendingMove()) {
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
            int damage = template.attackDamage();
            int remainingHp = Math.max(0, target.hp() - damage);
            target.setHp(remainingHp);
            mob.setAttackCooldownTicks(msToTicks(template.attackCooldownMs()));

            broadcast(new Packet.CombatHit(
                    mob.entityId(),
                    target.entityId(),
                    BASIC_ATTACK_SKILL_ID,
                    damage,
                    remainingHp
            ));
            broadcast(new Packet.EntityVitals(target.entityId(), remainingHp, target.maxHp()));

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
        player.setAttackCooldownTicks(0);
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
