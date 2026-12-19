package com.mmo.client;

import com.mmo.client.engine.EngineWindow;
import com.mmo.client.engine.camera.OrbitalCamera;
import com.mmo.client.engine.graphics.GlbModelData;
import com.mmo.client.engine.graphics.GlbModelLoader;
import com.mmo.client.engine.graphics.Mesh;
import com.mmo.client.engine.graphics.ShaderProgram;
import com.mmo.client.engine.graphics.StylizedModels;
import com.mmo.client.engine.graphics.TexturedMesh;
import com.mmo.client.hud.HudRenderer;
import com.mmo.client.hud.HudState;
import com.mmo.client.net.MmoTcpClient;
import com.mmo.client.world.AutoCombatController;
import com.mmo.client.world.ClientWorldState;
import com.mmo.client.world.VisualEntity;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

import static org.lwjgl.glfw.GLFW.*;

public final class MmoClientMain {

    private static final float PLAYER_SPEED = 7.0f;
    private static final float INPUT_SEND_INTERVAL = 0.05f; // 20 Hz alinhado ao tick do servidor
    private static final float MOVE_LOOKAHEAD = PLAYER_SPEED * INPUT_SEND_INTERVAL * 1.5f;
    private static final float ATTACK_INPUT_INTERVAL = 0.15f;
    private static final float INTERACT_INPUT_INTERVAL = 0.25f;
    private static final float CLIENT_TARGET_SCAN_RANGE = 4.5f; // Servidor valida alcance exato da skill
    private static final float CLIENT_INTERACT_SCAN_RANGE = 3.5f; // Servidor valida alcance exato de mineracao/ferreiro
    private static final float HP_BAR_BG_WIDTH = 1.24f;
    private static final float HP_BAR_FILL_WIDTH = 1.16f;

    public static void main(String[] args) {
        String host = args.length >= 1 ? args[0] : MmoTcpClient.DEFAULT_HOST;
        int port = args.length >= 2 ? Integer.parseInt(args[1]) : MmoTcpClient.DEFAULT_PORT;
        String playerName = args.length >= 3
                ? args[2]
                : "Hero" + ThreadLocalRandom.current().nextInt(1000, 9999);

        OrbitalCamera camera = new OrbitalCamera();
        ClientWorldState worldState = new ClientWorldState();
        worldState.setLocalPlayerName(playerName);
        HudState hudState = new HudState();
        AutoCombatController autoCombat = new AutoCombatController();

        MmoTcpClient tcpClient = tryConnect(host, port, playerName, hudState);

        String baseTitle = tcpClient != null
                ? playerName + " @ " + host + ":" + port
                : "MMO Engine 3D - Sprint 7 (Preview Offline)";

        try (EngineWindow window = new EngineWindow(1280, 720, formatWindowTitle(baseTitle, camera.getMode(), null, false), camera);
             ShaderProgram shader = ShaderProgram.createStylizedToonShader();
             ShaderProgram texturedShader = ShaderProgram.createTexturedToonShader();
             HudRenderer hudRenderer = new HudRenderer();
             Mesh terrainMesh = new Mesh(StylizedModels.createStarterTerrain(20, 2.0f));
             Mesh localHeroMesh = new Mesh(StylizedModels.createHeroMesh(true));
             Mesh remoteHeroMesh = new Mesh(StylizedModels.createHeroMesh(false));
             Mesh goblinMesh = new Mesh(StylizedModels.createGoblinMesh());
             TexturedMesh goblinGlbMesh = tryLoadTexturedGlb("/assets/mobs/goblin_scout.glb");
             Mesh npcMesh = new Mesh(StylizedModels.createNpcMesh());
             Mesh oreVeinMesh = new Mesh(StylizedModels.createOreVeinMesh());
             Mesh pillarMesh = new Mesh(StylizedModels.createRuinsPillarMesh());
             Mesh shadowMesh = new Mesh(StylizedModels.createContactShadow(0.62f));
             Mesh hpBarBgMesh = new Mesh(StylizedModels.createHealthBarBackground(HP_BAR_BG_WIDTH, 0.16f));
             Mesh hpBarPlayerFillMesh = new Mesh(StylizedModels.createHealthBarFill(HP_BAR_FILL_WIDTH, 0.10f, 0.22f, 0.85f, 0.36f));
             Mesh hpBarMonsterFillMesh = new Mesh(StylizedModels.createHealthBarFill(HP_BAR_FILL_WIDTH, 0.10f, 0.92f, 0.22f, 0.20f))) {

            Vector3f offlinePlayerPos = new Vector3f(0f, 0f, 0f);
            float offlineYaw = 0.0f;
            float offlineWalkPhase = 0.0f;

            Vector3f forward = new Vector3f();
            Vector3f right = new Vector3f();
            Vector3f moveDir = new Vector3f();
            Vector3f lightDir = new Vector3f(0.45f, 0.85f, 0.35f).normalize();
            Vector3f fogColor = new Vector3f(0.46f, 0.67f, 0.87f);

            Matrix4f identityModel = new Matrix4f();
            Matrix4f entityModel = new Matrix4f();
            Matrix4f shadowModel = new Matrix4f();
            Matrix4f barModel = new Matrix4f();
            Matrix4f[] pillarModels = {
                    new Matrix4f().translate(6f, 0f, -6f),
                    new Matrix4f().translate(-8f, 0f, -5f),
                    new Matrix4f().translate(0f, 0f, -14f)
            };

            OrbitalCamera.Mode lastDisplayedMode = camera.getMode();
            Packet.PlayerProgression lastDisplayedProgression = null;
            boolean lastDisplayedAuto = false;
            float inputSendTimer = 0.0f;
            float attackSendTimer = ATTACK_INPUT_INTERVAL;
            float interactSendTimer = INTERACT_INPUT_INTERVAL;
            boolean disconnectLogged = false;
            double lastTime = glfwGetTime();

            System.out.println(
                    "[mmo-client] Controles: WASD mover | ESPACO/1..6 skills | E minerar/refinar"
                            + " | B auto-combate | Botao Direito camera | V alternar camera"
            );

            while (!window.shouldClose()) {
                double now = glfwGetTime();
                float deltaTime = (float) Math.min(now - lastTime, 0.1);
                lastTime = now;

                if (window.consumeAutoCombatToggle()) {
                    boolean active = autoCombat.toggle();
                    String msg = active
                            ? "[AUTO] Combate Automatico ATIVADO! (WASD cancela)"
                            : "[AUTO] Combate Automatico DESATIVADO.";
                    hudState.pushLog(HudState.LogKind.SYSTEM, msg);
                    System.out.println(msg);
                }

                hudState.update(deltaTime);

                if (tcpClient != null) {
                    drainNetworkPackets(tcpClient, worldState, hudState);
                    if (!tcpClient.isConnected() && !disconnectLogged) {
                        autoCombat.disable();
                        hudState.pushLog(HudState.LogKind.SYSTEM, "Desconectado do servidor.");
                        System.err.println("[mmo-client] Desconectado do servidor.");
                        disconnectLogged = true;
                    }

                    // Movimento manual (WASD) desativa Auto-Combate imediatamente
                    if (autoCombat.isEnabled() && isAnyMoveKeyPressed(window)) {
                        autoCombat.disable();
                        hudState.pushLog(HudState.LogKind.SYSTEM, "[AUTO] Controle manual retomado.");
                    }

                    inputSendTimer += deltaTime;
                    if (tcpClient.isConnected() && inputSendTimer >= INPUT_SEND_INTERVAL) {
                        boolean sentMove = sendMoveIntentIfPressed(window, camera, worldState, tcpClient, forward, right, moveDir);
                        if (!sentMove && autoCombat.isEnabled()) {
                            Packet.MoveRequest autoMove = autoCombat.computeMoveRequest(worldState);
                            if (autoMove != null) {
                                tcpClient.send(autoMove);
                                sentMove = true;
                            }
                        }
                        inputSendTimer = sentMove ? 0.0f : INPUT_SEND_INTERVAL;
                    }

                    attackSendTimer += deltaTime;
                    if (tcpClient.isConnected() && attackSendTimer >= ATTACK_INPUT_INTERVAL) {
                        boolean sentAttack = sendAttackIntentIfPressed(window, worldState, tcpClient);
                        if (!sentAttack && autoCombat.isEnabled()) {
                            Packet.AttackRequest autoAttack = autoCombat.computeAttackRequest(worldState, hudState);
                            if (autoAttack != null) {
                                tcpClient.send(autoAttack);
                                sentAttack = true;
                            }
                        }
                        attackSendTimer = sentAttack ? 0.0f : ATTACK_INPUT_INTERVAL;
                    }

                    interactSendTimer += deltaTime;
                    if (tcpClient.isConnected() && interactSendTimer >= INTERACT_INPUT_INTERVAL) {
                        if (sendInteractIntentIfPressed(window, worldState, tcpClient)) {
                            interactSendTimer = 0.0f;
                        } else {
                            interactSendTimer = INTERACT_INPUT_INTERVAL;
                        }
                    }

                    worldState.update(deltaTime);

                    VisualEntity local = worldState.localPlayer();
                    if (local != null) {
                        camera.setTarget(local.renderX(), local.renderY() + 1.1f, local.renderZ());
                    }
                } else {
                    boolean moved = updateOfflinePreviewMovement(window, camera, offlinePlayerPos, forward, right, moveDir, deltaTime);
                    if (moved) {
                        offlineYaw = (float) Math.atan2(moveDir.x, moveDir.z);
                        offlineWalkPhase = (offlineWalkPhase + deltaTime * 11.0f) % ((float) (Math.PI * 2.0));
                    } else {
                        offlineWalkPhase = 0.0f;
                    }
                    camera.setTarget(offlinePlayerPos.x, offlinePlayerPos.y + 1.1f, offlinePlayerPos.z);
                }

                OrbitalCamera.Mode activeMode = camera.getMode();
                Packet.PlayerProgression currentProg = worldState.progression();
                boolean currentAuto = autoCombat.isEnabled();
                if (activeMode != lastDisplayedMode
                        || currentAuto != lastDisplayedAuto
                        || !Objects.equals(currentProg, lastDisplayedProgression)) {
                    window.setTitle(formatWindowTitle(baseTitle, activeMode, currentProg, currentAuto));
                    lastDisplayedMode = activeMode;
                    lastDisplayedProgression = currentProg;
                    lastDisplayedAuto = currentAuto;
                }

                camera.update(deltaTime);
                Matrix4f viewMatrix = camera.updateViewMatrix();

                window.beginFrame();

                shader.bind();
                shader.setUniformMatrix4f("uView", viewMatrix);
                shader.setUniformMatrix4f("uProjection", camera.getProjectionMatrix());
                shader.setUniform3f("uLightDir", lightDir);
                shader.setUniform3f("uCameraPos", camera.getPosition());
                shader.setUniform3f("uFogColor", fogColor);

                // 1. Terreno estilizado (planicie iniciante)
                shader.setUniform1i("uUnlit", 0);
                shader.setUniformMatrix4f("uModel", identityModel);
                terrainMesh.render();

                // 2. Pilares de ruinas estilizados
                for (Matrix4f pillarModel : pillarModels) {
                    shader.setUniformMatrix4f("uModel", pillarModel);
                    pillarMesh.render();
                }

                // 3. Entidades sincronizadas + sombras + barras de HP 3D
                if (tcpClient != null) {
                    int entityCount = worldState.entityCount();

                    // 3a. Sombras de contato no chao
                    shader.setUniform1i("uUnlit", 1);
                    for (int i = 0; i < entityCount; i++) {
                        VisualEntity entity = worldState.entityAt(i);
                        float shadowScale = switch (entity.entityType()) {
                            case MONSTER -> 0.85f;
                            case RESOURCE_NODE -> 1.25f;
                            case PLAYER, NPC -> 1.0f;
                        };
                        shadowModel.identity()
                                .translate(entity.renderX(), entity.renderY(), entity.renderZ())
                                .scale(shadowScale, 1.0f, shadowScale);
                        shader.setUniformMatrix4f("uModel", shadowModel);
                        shadowMesh.render();
                    }

                    // 3b. Modelos 3D estilizados (Heroi, Ferreiro, Veio de Aco Sombrio e fallback de Goblin)
                    shader.setUniform1i("uUnlit", 0);
                    boolean hasTexturedMonsters = false;
                    for (int i = 0; i < entityCount; i++) {
                        VisualEntity entity = worldState.entityAt(i);
                        if (entity.entityType() == EntityType.MONSTER && goblinGlbMesh != null) {
                            hasTexturedMonsters = true;
                            continue;
                        }
                        float yOffset = entity.walkBobY() + entity.hitPopY();
                        entityModel.identity()
                                .translate(entity.renderX(), entity.renderY() + yOffset, entity.renderZ())
                                .rotateY(entity.renderYaw())
                                .rotateX(entity.attackLungePitch())
                                .rotateZ(entity.walkTiltZ());
                        shader.setUniformMatrix4f("uModel", entityModel);
                        selectMesh(entity, localHeroMesh, remoteHeroMesh, goblinMesh, npcMesh, oreVeinMesh).render();
                    }

                    // 3b-glb. Monstros com modelo .glb texturizado real (Goblin)
                    if (hasTexturedMonsters && goblinGlbMesh != null) {
                        texturedShader.bind();
                        texturedShader.setUniformMatrix4f("uView", viewMatrix);
                        texturedShader.setUniformMatrix4f("uProjection", camera.getProjectionMatrix());
                        texturedShader.setUniform3f("uLightDir", lightDir);
                        texturedShader.setUniform3f("uCameraPos", camera.getPosition());
                        texturedShader.setUniform3f("uFogColor", fogColor);
                        texturedShader.setUniform1i("uAlbedoTex", 0);

                        for (int i = 0; i < entityCount; i++) {
                            VisualEntity entity = worldState.entityAt(i);
                            if (entity.entityType() != EntityType.MONSTER) {
                                continue;
                            }
                            float yOffset = entity.walkBobY() + entity.hitPopY();
                            entityModel.identity()
                                    .translate(entity.renderX(), entity.renderY() + yOffset, entity.renderZ())
                                    .rotateY(entity.renderYaw())
                                    .rotateX(entity.attackLungePitch())
                                    .rotateZ(entity.walkTiltZ());
                            texturedShader.setUniformMatrix4f("uModel", entityModel);
                            goblinGlbMesh.render();
                        }

                        // Restaura shader estilizado para as barras de HP 3D
                        shader.bind();
                    }

                    // 3c. Barras de HP 3D flutuantes voltadas para a camera
                    shader.setUniform1i("uUnlit", 1);
                    float camYaw = camera.getYawRad();
                    float camPitchTilt = -camera.getPitchRad() * 0.45f;
                    for (int i = 0; i < entityCount; i++) {
                        VisualEntity entity = worldState.entityAt(i);
                        if (!entity.hasVitals()) {
                            continue;
                        }
                        float barHeight = (entity.entityType() == EntityType.MONSTER) ? 1.65f : 2.25f;

                        barModel.identity()
                                .translate(entity.renderX(), entity.renderY() + barHeight, entity.renderZ())
                                .rotateY(camYaw)
                                .rotateX(camPitchTilt);
                        shader.setUniformMatrix4f("uModel", barModel);
                        hpBarBgMesh.render();

                        float ratio = entity.hpRatio();
                        if (ratio > 0.001f) {
                            barModel.translate(-HP_BAR_FILL_WIDTH * 0.5f, 0.0f, 0.0f)
                                    .scale(ratio, 1.0f, 1.0f);
                            shader.setUniformMatrix4f("uModel", barModel);
                            Mesh fillMesh = (entity.entityType() == EntityType.MONSTER)
                                    ? hpBarMonsterFillMesh
                                    : hpBarPlayerFillMesh;
                            fillMesh.render();
                        }
                    }
                } else {
                    shader.setUniform1i("uUnlit", 1);
                    shadowModel.identity().translate(offlinePlayerPos.x, offlinePlayerPos.y, offlinePlayerPos.z);
                    shader.setUniformMatrix4f("uModel", shadowModel);
                    shadowMesh.render();

                    shader.setUniform1i("uUnlit", 0);
                    float bobY = Math.abs((float) Math.sin(offlineWalkPhase)) * 0.11f;
                    float tiltZ = (float) Math.sin(offlineWalkPhase) * 0.07f;
                    entityModel.identity()
                            .translate(offlinePlayerPos.x, offlinePlayerPos.y + bobY, offlinePlayerPos.z)
                            .rotateY(offlineYaw)
                            .rotateZ(tiltZ);
                    shader.setUniformMatrix4f("uModel", entityModel);
                    localHeroMesh.render();
                }

                shader.unbind();

                // 4. HUD 2D em tela (HP, Aco Sombrio, Hotbar 1..6, Auto-Combate [B], Log & Banner)
                hudRenderer.render(
                        window.getWidth(),
                        window.getHeight(),
                        playerName,
                        tcpClient != null && tcpClient.isConnected(),
                        worldState,
                        hudState,
                        autoCombat,
                        activeMode
                );

                window.endFrame();
            }
        } finally {
            if (tcpClient != null) {
                tcpClient.close();
            }
        }
    }

    private static String formatWindowTitle(
            String baseTitle,
            OrbitalCamera.Mode mode,
            Packet.PlayerProgression prog,
            boolean autoCombatOn
    ) {
        String camLabel = (mode == OrbitalCamera.Mode.TOP_DOWN_ARCADE) ? "Top-Down [V]" : "Livre 3D [V]";
        String autoLabel = autoCombatOn ? "AUTO:ON [B]" : "AUTO:OFF [B]";
        if (prog == null) {
            return baseTitle + " | " + autoLabel + " | " + camLabel;
        }
        return baseTitle
                + " | Nv." + prog.combatLevel()
                + " | Arma +" + prog.weaponRefineLevel()
                + " | Aco:" + prog.oreBalance()
                + " | " + autoLabel
                + " | " + camLabel;
    }

    private static MmoTcpClient tryConnect(String host, int port, String playerName, HudState hudState) {
        try {
            MmoTcpClient client = MmoTcpClient.connect(host, port);
            client.send(new Packet.Handshake(MmoTcpClient.PROTOCOL_VERSION, playerName));
            hudState.pushLog(HudState.LogKind.SYSTEM, "Conectado a " + host + ":" + port + " como " + playerName);
            System.out.println("[mmo-client] Conectado a " + host + ":" + port + " como " + playerName);
            return client;
        } catch (IOException e) {
            hudState.pushLog(HudState.LogKind.SYSTEM, "Modo offline. Inicie :mmo-server:run para multiplayer.");
            System.err.println(
                    "[mmo-client] Nao foi possivel conectar em " + host + ":" + port
                            + " (" + e.getMessage() + "). Iniciando em preview visual offline."
                            + " Para multiplayer, inicie antes: .\\gradlew.bat :mmo-server:run"
            );
            return null;
        }
    }

    private static void drainNetworkPackets(MmoTcpClient tcpClient, ClientWorldState worldState, HudState hudState) {
        Packet packet;
        while ((packet = tcpClient.pollPacket()) != null) {
            worldState.applyPacket(packet);
            switch (packet) {
                case Packet.LoginSuccess login -> {
                    hudState.pushLog(HudState.LogKind.SYSTEM, "Bem-vindo! Aperte B para Auto-Combate ou E para minerar.");
                    System.out.println(
                            "[mmo-client] Login confirmado: entityId=" + login.playerEntityId()
                                    + " tick=" + login.serverTick()
                    );
                }
                case Packet.EntitySpawn spawn -> System.out.println(
                        "[mmo-client] Spawn " + spawn.entityType() + " '" + spawn.name()
                                + "' em (" + spawn.x() + ", " + spawn.y() + ", " + spawn.z() + ")"
                );
                case Packet.EntityDespawn despawn -> System.out.println(
                        "[mmo-client] Despawn entityId=" + despawn.entityId()
                );
                case Packet.CombatHit hit -> {
                    if (hit.attackerEntityId().equals(worldState.localPlayerId())) {
                        hudState.triggerSkillCooldown(hit.skillId());
                    }
                    VisualEntity atk = worldState.findEntity(hit.attackerEntityId());
                    VisualEntity tgt = worldState.findEntity(hit.targetEntityId());
                    String atkName = atk != null ? atk.name() : "Entidade";
                    String tgtName = tgt != null ? tgt.name() : "Alvo";
                    String line = atkName + " -> " + tgtName + " -" + hit.damage() + " HP (" + hit.targetRemainingHp() + ")";
                    hudState.pushLog(HudState.LogKind.COMBAT, line);
                    System.out.println("[COMBATE] " + line);
                }
                case Packet.ChatMessage chat -> {
                    hudState.recordServerMessage(chat.sender(), chat.message());
                    System.out.println("[" + chat.sender() + "] " + chat.message());
                }
                default -> {
                }
            }
        }
    }

    private static boolean isAnyMoveKeyPressed(EngineWindow window) {
        return window.isKeyPressed(GLFW_KEY_W)
                || window.isKeyPressed(GLFW_KEY_S)
                || window.isKeyPressed(GLFW_KEY_A)
                || window.isKeyPressed(GLFW_KEY_D);
    }

    private static boolean sendAttackIntentIfPressed(
            EngineWindow window,
            ClientWorldState worldState,
            MmoTcpClient tcpClient
    ) {
        Short selectedSkill = null;
        if (window.isKeyPressed(GLFW_KEY_SPACE) || window.isKeyPressed(GLFW_KEY_1)) {
            selectedSkill = (short) 0;
        } else if (window.isKeyPressed(GLFW_KEY_2)) {
            selectedSkill = worldState.unlockedSkillAtSlot(1);
        } else if (window.isKeyPressed(GLFW_KEY_3)) {
            selectedSkill = worldState.unlockedSkillAtSlot(2);
        } else if (window.isKeyPressed(GLFW_KEY_4)) {
            selectedSkill = worldState.unlockedSkillAtSlot(3);
        } else if (window.isKeyPressed(GLFW_KEY_5)) {
            selectedSkill = worldState.unlockedSkillAtSlot(4);
        } else if (window.isKeyPressed(GLFW_KEY_6)) {
            selectedSkill = worldState.unlockedSkillAtSlot(5);
        }

        if (selectedSkill == null) {
            return false;
        }

        VisualEntity target = worldState.findNearestMonster(CLIENT_TARGET_SCAN_RANGE);
        if (target == null) {
            return false;
        }
        tcpClient.send(new Packet.AttackRequest(target.entityId(), selectedSkill));
        return true;
    }

    private static boolean sendInteractIntentIfPressed(
            EngineWindow window,
            ClientWorldState worldState,
            MmoTcpClient tcpClient
    ) {
        if (!window.isKeyPressed(GLFW_KEY_E)) {
            return false;
        }
        VisualEntity target = worldState.findNearestInteractable(CLIENT_INTERACT_SCAN_RANGE);
        if (target == null) {
            return false;
        }
        tcpClient.send(new Packet.InteractRequest(target.entityId()));
        return true;
    }

    private static boolean sendMoveIntentIfPressed(
            EngineWindow window,
            OrbitalCamera camera,
            ClientWorldState worldState,
            MmoTcpClient tcpClient,
            Vector3f forward,
            Vector3f right,
            Vector3f moveDir
    ) {
        VisualEntity local = worldState.localPlayer();
        if (local == null) {
            return false;
        }

        computeMoveDirection(window, camera, forward, right, moveDir);
        if (moveDir.lengthSquared() <= 0.0001f) {
            return false;
        }

        moveDir.normalize().mul(MOVE_LOOKAHEAD);
        float targetX = local.targetX() + moveDir.x;
        float targetY = local.targetY();
        float targetZ = local.targetZ() + moveDir.z;
        tcpClient.send(new Packet.MoveRequest(targetX, targetY, targetZ));
        return true;
    }

    private static boolean updateOfflinePreviewMovement(
            EngineWindow window,
            OrbitalCamera camera,
            Vector3f playerPos,
            Vector3f forward,
            Vector3f right,
            Vector3f moveDir,
            float deltaTime
    ) {
        computeMoveDirection(window, camera, forward, right, moveDir);
        if (moveDir.lengthSquared() > 0.0001f) {
            moveDir.normalize().mul(PLAYER_SPEED * deltaTime);
            playerPos.add(moveDir);
            return true;
        }
        return false;
    }

    private static void computeMoveDirection(
            EngineWindow window,
            OrbitalCamera camera,
            Vector3f forward,
            Vector3f right,
            Vector3f moveDir
    ) {
        camera.computeForwardXZ(forward);
        camera.computeRightXZ(right);
        moveDir.zero();

        if (window.isKeyPressed(GLFW_KEY_W)) {
            moveDir.add(forward);
        }
        if (window.isKeyPressed(GLFW_KEY_S)) {
            moveDir.sub(forward);
        }
        if (window.isKeyPressed(GLFW_KEY_D)) {
            moveDir.add(right);
        }
        if (window.isKeyPressed(GLFW_KEY_A)) {
            moveDir.sub(right);
        }
    }

    private static Mesh selectMesh(
            VisualEntity entity,
            Mesh localHeroMesh,
            Mesh remoteHeroMesh,
            Mesh goblinMesh,
            Mesh npcMesh,
            Mesh oreVeinMesh
    ) {
        if (entity.isLocalPlayer()) {
            return localHeroMesh;
        }
        return switch (entity.entityType()) {
            case PLAYER -> remoteHeroMesh;
            case MONSTER -> goblinMesh;
            case NPC -> npcMesh;
            case RESOURCE_NODE -> oreVeinMesh;
        };
    }

    private static TexturedMesh tryLoadTexturedGlb(String resourcePath) {
        try {
            GlbModelData data = GlbModelLoader.loadFromResource(resourcePath);
            TexturedMesh mesh = new TexturedMesh(data);
            System.out.println(
                    "[mmo-client] Modelo 3D GLB carregado: " + resourcePath
                            + " (" + data.vertexCount() + " vertices, " + data.triangleCount() + " triangulos)"
            );
            return mesh;
        } catch (Exception e) {
            System.err.println(
                    "[mmo-client] Aviso: falha ao carregar " + resourcePath
                            + " (" + e.getMessage() + "). Usando modelo procedural de fallback."
            );
            return null;
        }
    }
}