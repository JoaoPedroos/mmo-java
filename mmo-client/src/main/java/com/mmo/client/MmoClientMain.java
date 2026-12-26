package com.mmo.client;

import com.mmo.client.engine.EngineWindow;
import com.mmo.client.engine.camera.OrbitalCamera;
import com.mmo.client.engine.graphics.GlbModelData;
import com.mmo.client.engine.graphics.GlbModelLoader;
import com.mmo.client.engine.graphics.GlbScene;
import com.mmo.client.engine.graphics.Mesh;
import com.mmo.client.engine.graphics.ShaderProgram;
import com.mmo.client.engine.graphics.StylizedModels;
import com.mmo.client.engine.graphics.TexturedMesh;
import com.mmo.client.hud.HudModalManager;
import com.mmo.client.hud.HudRenderer;
import com.mmo.client.hud.HudState;
import com.mmo.client.net.MmoTcpClient;
import com.mmo.client.world.AutoCombatController;
import com.mmo.client.world.AvataraInteractionController;
import com.mmo.client.world.ClientWorldState;
import com.mmo.client.world.CombatVfxManager;
import com.mmo.client.world.VisualEntity;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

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
    private static final Path PROFILE_FILE = Path.of("mmo-player.cfg");

    public static void main(String[] args) {
        String host = args.length >= 1 ? args[0] : MmoTcpClient.DEFAULT_HOST;
        int port = args.length >= 2 ? Integer.parseInt(args[1]) : MmoTcpClient.DEFAULT_PORT;
        String playerName = args.length >= 3
                ? args[2]
                : loadOrCreatePlayerName();

        OrbitalCamera camera = new OrbitalCamera();
        // Inicia na perspectiva 2.5D Quarter-View classica do AVATARA (V alterna os 3 modos)
        camera.snapToMode(OrbitalCamera.Mode.AVATARA_QUARTER);

        ClientWorldState worldState = new ClientWorldState();
        worldState.setLocalPlayerName(playerName);
        HudState hudState = new HudState();
        HudModalManager modalManager = new HudModalManager();
        AutoCombatController autoCombat = new AutoCombatController();
        AvataraInteractionController avataraInteraction = new AvataraInteractionController();
        CombatVfxManager vfxManager = new CombatVfxManager();

        MmoTcpClient tcpClient = tryConnect(host, port, playerName, hudState);

        String baseTitle = tcpClient != null
                ? playerName + " @ " + host + ":" + port
                : "MMO Engine 3D - Edicao AVATARA (Preview Offline)";

        try (EngineWindow window = new EngineWindow(1280, 720, formatWindowTitle(baseTitle, camera.getMode(), null, false), camera);
             ShaderProgram shader = ShaderProgram.createStylizedToonShader();
             ShaderProgram texturedShader = ShaderProgram.createTexturedToonShader();
             HudRenderer hudRenderer = new HudRenderer();
             GlbScene medievalMapScene = tryLoadGlbScene("/assets/maps/medieval_map.glb");
             Mesh terrainMesh = new Mesh(StylizedModels.createStarterTerrain(20, 2.0f));
             Mesh localHeroMesh = new Mesh(StylizedModels.createHeroMesh(true));
             Mesh remoteHeroMesh = new Mesh(StylizedModels.createHeroMesh(false));
             Mesh goblinMesh = new Mesh(StylizedModels.createGoblinMesh());
             TexturedMesh goblinGlbMesh = tryLoadTexturedGlb("/assets/mobs/goblin_scout.glb");
             TexturedMesh heroAdventurerGlb = tryLoadTexturedGlb("/assets/characters/hero_adventurer.glb");
             TexturedMesh heroKnightGlb = tryLoadTexturedGlb("/assets/characters/hero_knight.glb");
             TexturedMesh heroArcanistGlb = tryLoadTexturedGlb("/assets/characters/hero_arcanist.glb");
             TexturedMesh heroBlacksmithGlb = tryLoadTexturedGlb("/assets/characters/hero_blacksmith.glb");
             TexturedMesh heroLegendaryGlb = tryLoadTexturedGlb("/assets/characters/hero_legendary.glb");
             TexturedMesh bossChestGlb = tryLoadTexturedGlb("/assets/props/boss_chest_gold.glb");
             Mesh npcMesh = new Mesh(StylizedModels.createNpcMesh());
             Mesh oreVeinMesh = new Mesh(StylizedModels.createOreVeinMesh());
             Mesh bossChestMesh = new Mesh(StylizedModels.createBossChestMesh());
             Mesh pillarMesh = new Mesh(StylizedModels.createRuinsPillarMesh());
             Mesh treeMesh = new Mesh(StylizedModels.createTreeMesh());
             Mesh forgeMesh = new Mesh(StylizedModels.createForgeAnvilMesh());
             Mesh shadowMesh = new Mesh(StylizedModels.createContactShadow(0.62f));
             Mesh heroAuraRingMesh = new Mesh(StylizedModels.createMagicRingMesh(0.76f, 0.88f, 0.03f, 0.98f, 0.82f, 0.28f, false));
             Mesh targetLockRingMesh = new Mesh(StylizedModels.createMagicRingMesh(0.84f, 0.98f, 0.035f, 0.98f, 0.24f, 0.22f, true));
             Mesh clickDestRingMesh = new Mesh(StylizedModels.createMagicRingMesh(0.42f, 0.56f, 0.035f, 0.36f, 0.96f, 0.72f, true));
             Mesh vfxGoldWaveMesh = new Mesh(StylizedModels.createMagicRingMesh(0.72f, 0.96f, 0.08f, 1.00f, 0.84f, 0.26f, false));
             Mesh vfxArcaneWaveMesh = new Mesh(StylizedModels.createMagicRingMesh(0.70f, 0.98f, 0.10f, 0.76f, 0.44f, 1.00f, true));
             Mesh vfxHealWaveMesh = new Mesh(StylizedModels.createMagicRingMesh(0.68f, 0.88f, 0.08f, 0.32f, 0.98f, 0.56f, false));
             Mesh vfxCrimsonWaveMesh = new Mesh(StylizedModels.createMagicRingMesh(0.74f, 1.00f, 0.08f, 0.98f, 0.22f, 0.26f, true));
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
            Vector3f fogColor = new Vector3f(0.48f, 0.69f, 0.88f);

            Matrix4f identityModel = new Matrix4f();
            Matrix4f entityModel = new Matrix4f();
            Matrix4f shadowModel = new Matrix4f();
            Matrix4f ringModel = new Matrix4f();
            Matrix4f barModel = new Matrix4f();
            Matrix4f viewProjection = new Matrix4f();
            Matrix4f forgeModel = new Matrix4f().translate(-5.8f, 0f, -5.6f).rotateY(0.65f);
            Matrix4f[] pillarModels = {
                    // Ruinas da estrada inicial
                    new Matrix4f().translate(6f, 0f, -6f),
                    new Matrix4f().translate(-8f, 0f, -5f),
                    new Matrix4f().translate(0f, 0f, -14f),
                    // 4 pilares marcando a Arena do World Boss (24, -22)
                    new Matrix4f().translate(17.5f, 0f, -15.5f).scale(1.25f),
                    new Matrix4f().translate(30.5f, 0f, -15.5f).scale(1.25f),
                    new Matrix4f().translate(17.5f, 0f, -28.5f).scale(1.25f),
                    new Matrix4f().translate(30.5f, 0f, -28.5f).scale(1.25f)
            };
            Matrix4f[] treeModels = {
                    new Matrix4f().translate(-11f, 0f, -13f).scale(1.10f),
                    new Matrix4f().translate(-16f, 0f, -6f).scale(1.25f),
                    new Matrix4f().translate(-14f, 0f, 11f).scale(1.05f),
                    new Matrix4f().translate(-3f, 0f, 14f).scale(1.20f),
                    new Matrix4f().translate(7f, 0f, 16f).scale(1.15f),
                    new Matrix4f().translate(22f, 0f, 8f).scale(1.30f),
                    new Matrix4f().translate(27f, 0f, -5f).scale(1.10f),
                    new Matrix4f().translate(8f, 0f, -22f).scale(1.20f),
                    new Matrix4f().translate(-5f, 0f, -24f).scale(1.25f)
            };

            OrbitalCamera.Mode lastDisplayedMode = camera.getMode();
            Packet.PlayerProgression lastDisplayedProgression = null;
            boolean lastDisplayedAuto = false;
            float inputSendTimer = 0.0f;
            float attackSendTimer = ATTACK_INPUT_INTERVAL;
            float interactSendTimer = INTERACT_INPUT_INTERVAL;
            boolean disconnectLogged = false;
            float[] clickXY = new float[2];
            float[] groundHitXZ = new float[2];
            String lastRenderedClass = hudState.playerClassLabel();
            double lastTime = glfwGetTime();

            System.out.println(
                    "[mmo-client] Edicao AVATARA: Clique Esq mover/alvo | WASD mover | 1..6 skills | Q cura | E usar"
                            + " | C avatar | I forja | M mercado | B auto | V camera (Avatara/Livre/TopDown)"
            );

            while (!window.shouldClose()) {
                double now = glfwGetTime();
                float deltaTime = (float) Math.min(now - lastTime, 0.1);
                lastTime = now;

                if (window.consumeEscapePressed()) {
                    if (modalManager.isOpen()) {
                        modalManager.close();
                    } else if (avataraInteraction.selectedTargetId() != null || avataraInteraction.hasMoveDestination()) {
                        avataraInteraction.clearSelection();
                    } else {
                        window.requestClose();
                        break;
                    }
                }

                HudModalManager.ModalType modalToggle = window.consumeModalToggle();
                if (modalToggle != null) {
                    String syncCmd = modalManager.toggleModal(modalToggle);
                    if (syncCmd != null && tcpClient != null && tcpClient.isConnected()) {
                        tcpClient.send(new Packet.ChatMessage(playerName, syncCmd));
                    }
                }

                if (window.consumeLeftClick(clickXY)) {
                    if (modalManager.isPointOverUi(clickXY[0], clickXY[1], window.getWidth(), window.getHeight())) {
                        String clickCmd = modalManager.handleClick(clickXY[0], clickXY[1], window.getWidth(), window.getHeight());
                        if ("LOCAL:AUTO".equals(clickCmd)) {
                            toggleAutoCombatWithFeedback(autoCombat, avataraInteraction, hudState);
                        } else if ("LOCAL:CAM".equals(clickCmd)) {
                            OrbitalCamera.Mode m = camera.cycleAvataraModes();
                            hudState.pushLog(HudState.LogKind.SYSTEM, "[CAMERA] Modo alterado para: " + m);
                        } else if (clickCmd != null) {
                            if (tcpClient != null && tcpClient.isConnected()) {
                                tcpClient.send(new Packet.ChatMessage(playerName, clickCmd));
                            } else {
                                hudState.pushLog(HudState.LogKind.SYSTEM, "Conecte ao servidor para usar Avatares/Forja/Mercado.");
                            }
                        }
                    } else if (camera.unprojectToGroundXZ(
                            clickXY[0], clickXY[1], window.getWidth(), window.getHeight(), 0.0f, groundHitXZ)) {
                        if (tcpClient != null && tcpClient.isConnected()) {
                            avataraInteraction.handleWorldClick(worldState, groundHitXZ[0], groundHitXZ[1]);
                        } else {
                            // No preview offline tambem permite Click-to-Move instantaneo!
                            offlineYaw = (float) Math.atan2(groundHitXZ[0] - offlinePlayerPos.x, groundHitXZ[1] - offlinePlayerPos.z);
                        }
                    }
                }

                hudState.setChatInput(window.isChatInputActive(), window.chatInputText());
                String submittedChat = window.consumeSubmittedChat();
                if (submittedChat != null) {
                    if (tcpClient != null && tcpClient.isConnected()) {
                        tcpClient.send(new Packet.ChatMessage(playerName, submittedChat));
                    } else {
                        hudState.pushLog(HudState.LogKind.SYSTEM, "Conecte ao servidor para usar chat/comandos.");
                    }
                }

                if (window.consumeAutoCombatToggle()) {
                    toggleAutoCombatWithFeedback(autoCombat, avataraInteraction, hudState);
                }

                hudState.update(deltaTime);
                avataraInteraction.updateVisualTimers(deltaTime);
                vfxManager.update(deltaTime);

                if (tcpClient != null) {
                    drainNetworkPackets(tcpClient, worldState, hudState, modalManager, vfxManager);
                    if (!tcpClient.isConnected() && !disconnectLogged) {
                        autoCombat.disable();
                        avataraInteraction.clearSelection();
                        hudState.pushLog(HudState.LogKind.SYSTEM, "Desconectado do servidor.");
                        System.err.println("[mmo-client] Desconectado do servidor.");
                        disconnectLogged = true;
                    }

                    // Efeito de Ascensao Dourada 3D ao transformar de Avatar/Classe!
                    String currentClass = hudState.playerClassLabel();
                    if (!Objects.equals(currentClass, lastRenderedClass)) {
                        lastRenderedClass = currentClass;
                        VisualEntity local = worldState.localPlayer();
                        if (local != null) {
                            vfxManager.spawn(CombatVfxManager.VfxStyle.ARCANE_BURST,
                                    local.renderX(), local.renderY(), local.renderZ(), 0.45f, 2.45f, 0.70f, 4.5f);
                            vfxManager.spawn(CombatVfxManager.VfxStyle.GOLD_SLASH,
                                    local.renderX(), local.renderY() + 0.25f, local.renderZ(), 0.35f, 1.95f, 0.55f, -3.5f);
                        }
                    }

                    // Movimento manual (WASD) cancela Auto-Combate e Click-to-Move imediatamente
                    if (isAnyMoveKeyPressed(window)) {
                        avataraInteraction.cancelClickMovement();
                        if (autoCombat.isEnabled()) {
                            autoCombat.disable();
                            hudState.pushLog(HudState.LogKind.SYSTEM, "[AUTO] Controle manual retomado.");
                        }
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
                        if (!sentMove) {
                            Packet.MoveRequest clickMove = avataraInteraction.computeClickMoveRequest(worldState);
                            if (clickMove != null) {
                                tcpClient.send(clickMove);
                                sentMove = true;
                            }
                        }
                        inputSendTimer = sentMove ? 0.0f : INPUT_SEND_INTERVAL;
                    }

                    attackSendTimer += deltaTime;
                    if (tcpClient.isConnected() && attackSendTimer >= ATTACK_INPUT_INTERVAL) {
                        boolean sentAttack = sendAttackIntentIfPressed(window, worldState, avataraInteraction, tcpClient);
                        if (!sentAttack && autoCombat.isEnabled()) {
                            Packet.AttackRequest autoAttack = autoCombat.computeAttackRequest(worldState, hudState);
                            if (autoAttack != null) {
                                tcpClient.send(autoAttack);
                                sentAttack = true;
                            }
                        }
                        if (!sentAttack) {
                            Packet.AttackRequest clickAttack = avataraInteraction.computeClickAttackRequest(worldState, hudState);
                            if (clickAttack != null) {
                                tcpClient.send(clickAttack);
                                sentAttack = true;
                            }
                        }
                        attackSendTimer = sentAttack ? 0.0f : ATTACK_INPUT_INTERVAL;
                    }

                    interactSendTimer += deltaTime;
                    if (tcpClient.isConnected() && interactSendTimer >= INTERACT_INPUT_INTERVAL) {
                        boolean sentInteract = sendInteractIntentIfPressed(window, worldState, tcpClient);
                        if (!sentInteract && autoCombat.isEnabled()) {
                            Packet.InteractRequest autoHeal = autoCombat.computeHealRequest(worldState, hudState);
                            if (autoHeal != null) {
                                tcpClient.send(autoHeal);
                                sentInteract = true;
                            }
                        }
                        if (!sentInteract) {
                            Packet.InteractRequest clickInteract = avataraInteraction.computeClickInteractRequest(worldState);
                            if (clickInteract != null) {
                                tcpClient.send(clickInteract);
                                sentInteract = true;
                            }
                        }
                        interactSendTimer = sentInteract ? 0.0f : INTERACT_INPUT_INTERVAL;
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
                VisualEntity selectedTarget = avataraInteraction.resolveSelectedTarget(worldState);

                window.beginFrame();

                shader.bind();
                shader.setUniformMatrix4f("uView", viewMatrix);
                shader.setUniformMatrix4f("uProjection", camera.getProjectionMatrix());
                shader.setUniform3f("uLightDir", lightDir);
                shader.setUniform3f("uCameraPos", camera.getPosition());
                shader.setUniform3f("uFogColor", fogColor);

                // 1 & 2. Mapa Medieval 3D esculpido (.glb) ou terreno estilizado de fallback
                if (medievalMapScene != null) {
                    texturedShader.bind();
                    texturedShader.setUniformMatrix4f("uView", viewMatrix);
                    texturedShader.setUniformMatrix4f("uProjection", camera.getProjectionMatrix());
                    texturedShader.setUniform3f("uLightDir", lightDir);
                    texturedShader.setUniform3f("uCameraPos", camera.getPosition());
                    texturedShader.setUniform3f("uFogColor", fogColor);
                    texturedShader.setUniform1i("uAlbedoTex", 0);
                    texturedShader.setUniformMatrix4f("uModel", identityModel);
                    medievalMapScene.render();
                    shader.bind();
                } else {
                    shader.setUniform1i("uUnlit", 0);
                    shader.setUniformMatrix4f("uModel", identityModel);
                    terrainMesh.render();

                    for (Matrix4f pillarModel : pillarModels) {
                        shader.setUniformMatrix4f("uModel", pillarModel);
                        pillarMesh.render();
                    }
                    for (Matrix4f treeModel : treeModels) {
                        shader.setUniformMatrix4f("uModel", treeModel);
                        treeMesh.render();
                    }
                    shader.setUniformMatrix4f("uModel", forgeModel);
                    forgeMesh.render();
                }

                // 3. Entidades sincronizadas + Aneis Magicos 3D + VFX de Skills + Barras de HP
                if (tcpClient != null) {
                    int entityCount = worldState.entityCount();
                    float spinAngle = (float) (now * 1.65);

                    // 3a. Sombras de contato + Aneis Magicos no chao (Aura, Target Lock, Click-to-Move, VFX)
                    shader.setUniform1i("uUnlit", 1);
                    for (int i = 0; i < entityCount; i++) {
                        VisualEntity entity = worldState.entityAt(i);
                        float shadowScale = switch (entity.entityType()) {
                            case MONSTER -> entity.isBoss() ? 1.85f : 0.90f;
                            case RESOURCE_NODE -> entity.isBossChest() ? 1.35f : 1.25f;
                            case PLAYER, NPC -> 1.05f;
                        };
                        shadowModel.identity()
                                .translate(entity.renderX(), entity.renderY(), entity.renderZ())
                                .scale(shadowScale, 1.0f, shadowScale);
                        shader.setUniformMatrix4f("uModel", shadowModel);
                        shadowMesh.render();

                        if (entity.isLocalPlayer()) {
                            float pulse = 1.0f + (float) Math.sin(now * 3.2) * 0.04f;
                            ringModel.identity()
                                    .translate(entity.renderX(), entity.renderY(), entity.renderZ())
                                    .rotateY(spinAngle * 0.6f)
                                    .scale(pulse, 1.0f, pulse);
                            shader.setUniformMatrix4f("uModel", ringModel);
                            heroAuraRingMesh.render();
                        }
                    }

                    // Target Lock Ring girando sob o alvo selecionado!
                    if (selectedTarget != null) {
                        float tScale = selectedTarget.isBoss() ? 1.75f : 1.05f;
                        float pulse = tScale * (1.0f + (float) Math.sin(now * 6.0) * 0.06f);
                        ringModel.identity()
                                .translate(selectedTarget.renderX(), selectedTarget.renderY(), selectedTarget.renderZ())
                                .rotateY(-spinAngle * 1.25f)
                                .scale(pulse, 1.0f, pulse);
                        shader.setUniformMatrix4f("uModel", ringModel);
                        targetLockRingMesh.render();
                    }

                    // Marcador luminoso de Click-to-Move no chao
                    if (avataraInteraction.hasMoveDestination()) {
                        float pulse = 0.85f + (float) Math.sin(avataraInteraction.destBeaconPulse()) * 0.16f;
                        ringModel.identity()
                                .translate(avataraInteraction.moveDestX(), 0.0f, avataraInteraction.moveDestZ())
                                .rotateY(spinAngle * 1.4f)
                                .scale(pulse, 1.0f, pulse);
                        shader.setUniformMatrix4f("uModel", ringModel);
                        clickDestRingMesh.render();
                    }

                    // Ondas de Impacto / Skills / Cura 3D (CombatVfxManager, zero alocacao)
                    for (int i = 0; i < CombatVfxManager.MAX_SLOTS; i++) {
                        CombatVfxManager.VfxSlot slot = vfxManager.slotAt(i);
                        if (!slot.isActive()) {
                            continue;
                        }
                        float sc = slot.currentScale();
                        ringModel.identity()
                                .translate(slot.x(), slot.currentY(), slot.z())
                                .rotateY(slot.yaw())
                                .scale(sc, 1.0f, sc);
                        shader.setUniformMatrix4f("uModel", ringModel);
                        Mesh waveMesh = switch (slot.style()) {
                            case GOLD_SLASH -> vfxGoldWaveMesh;
                            case ARCANE_BURST -> vfxArcaneWaveMesh;
                            case EMERALD_HEAL -> vfxHealWaveMesh;
                            case CRIMSON_BOSS -> vfxCrimsonWaveMesh;
                        };
                        waveMesh.render();
                    }

                    // 3b. Entidades procedurais (Veios de Aco Sombrio + fallbacks caso algum GLB falte)
                    shader.setUniform1i("uUnlit", 0);
                    for (int i = 0; i < entityCount; i++) {
                        VisualEntity entity = worldState.entityAt(i);
                        TexturedMesh glb = selectTexturedAvatarOrEntityGlb(
                                entity,
                                hudState.playerClassLabel(),
                                goblinGlbMesh,
                                heroAdventurerGlb,
                                heroKnightGlb,
                                heroArcanistGlb,
                                heroBlacksmithGlb,
                                heroLegendaryGlb,
                                bossChestGlb
                        );
                        if (glb != null) {
                            continue;
                        }
                        float yOffset = entity.walkBobY() + entity.hitPopY();
                        float scale = entity.isBoss() ? 1.85f : 1.0f;
                        if (entity.isBossChest()) {
                            yOffset += (float) Math.sin(now * 3.5) * 0.05f + 0.05f;
                        }
                        entityModel.identity()
                                .translate(entity.renderX(), entity.renderY() + yOffset, entity.renderZ())
                                .rotateY(entity.renderYaw())
                                .rotateX(entity.attackLungePitch())
                                .rotateZ(entity.walkTiltZ())
                                .scale(scale);
                        shader.setUniformMatrix4f("uModel", entityModel);
                        selectMesh(entity, localHeroMesh, remoteHeroMesh, goblinMesh, npcMesh, oreVeinMesh, bossChestMesh).render();
                    }

                    // 3b-glb. Avatares 3D Esculpidos (Classes), Mestre Ferreiro, Bau Dourado, Goblins & Rei Goblin!
                    texturedShader.bind();
                    texturedShader.setUniformMatrix4f("uView", viewMatrix);
                    texturedShader.setUniformMatrix4f("uProjection", camera.getProjectionMatrix());
                    texturedShader.setUniform3f("uLightDir", lightDir);
                    texturedShader.setUniform3f("uCameraPos", camera.getPosition());
                    texturedShader.setUniform3f("uFogColor", fogColor);
                    texturedShader.setUniform1i("uAlbedoTex", 0);

                    for (int i = 0; i < entityCount; i++) {
                        VisualEntity entity = worldState.entityAt(i);
                        TexturedMesh glb = selectTexturedAvatarOrEntityGlb(
                                entity,
                                hudState.playerClassLabel(),
                                goblinGlbMesh,
                                heroAdventurerGlb,
                                heroKnightGlb,
                                heroArcanistGlb,
                                heroBlacksmithGlb,
                                heroLegendaryGlb,
                                bossChestGlb
                        );
                        if (glb == null) {
                            continue;
                        }
                        float yOffset = entity.walkBobY() + entity.hitPopY();
                        float scale = entity.isBoss() ? 1.95f : (entity.entityType() == EntityType.NPC ? 1.08f : 1.0f);
                        if (entity.isBossChest()) {
                            yOffset += (float) Math.sin(now * 3.5) * 0.05f + 0.03f;
                            scale = 1.15f;
                        }
                        entityModel.identity()
                                .translate(entity.renderX(), entity.renderY() + yOffset, entity.renderZ())
                                .rotateY(entity.renderYaw())
                                .rotateX(entity.attackLungePitch())
                                .rotateZ(entity.walkTiltZ())
                                .scale(scale);
                        texturedShader.setUniformMatrix4f("uModel", entityModel);
                        glb.render();
                    }

                    // Restaura shader estilizado para as barras de HP 3D
                    shader.bind();

                    // 3c. Barras de HP 3D flutuantes voltadas para a camera
                    shader.setUniform1i("uUnlit", 1);
                    float camYaw = camera.getYawRad();
                    float camPitchTilt = -camera.getPitchRad() * 0.45f;
                    for (int i = 0; i < entityCount; i++) {
                        VisualEntity entity = worldState.entityAt(i);
                        if (!entity.hasVitals()) {
                            continue;
                        }
                        float barHeight = entity.isBoss()
                                ? 3.05f
                                : ((entity.entityType() == EntityType.MONSTER) ? 1.72f : 2.22f);
                        float barWidthScale = entity.isBoss() ? 1.70f : 1.0f;

                        barModel.identity()
                                .translate(entity.renderX(), entity.renderY() + barHeight, entity.renderZ())
                                .rotateY(camYaw)
                                .rotateX(camPitchTilt)
                                .scale(barWidthScale, entity.isBoss() ? 1.25f : 1.0f, 1.0f);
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

                    ringModel.identity()
                            .translate(offlinePlayerPos.x, offlinePlayerPos.y, offlinePlayerPos.z)
                            .rotateY((float) (now * 1.1));
                    shader.setUniformMatrix4f("uModel", ringModel);
                    heroAuraRingMesh.render();

                    float bobY = Math.abs((float) Math.sin(offlineWalkPhase)) * 0.11f;
                    float tiltZ = (float) Math.sin(offlineWalkPhase) * 0.07f;
                    entityModel.identity()
                            .translate(offlinePlayerPos.x, offlinePlayerPos.y + bobY, offlinePlayerPos.z)
                            .rotateY(offlineYaw)
                            .rotateZ(tiltZ);
                    if (heroKnightGlb != null) {
                        texturedShader.bind();
                        texturedShader.setUniformMatrix4f("uView", viewMatrix);
                        texturedShader.setUniformMatrix4f("uProjection", camera.getProjectionMatrix());
                        texturedShader.setUniform3f("uLightDir", lightDir);
                        texturedShader.setUniform3f("uCameraPos", camera.getPosition());
                        texturedShader.setUniform3f("uFogColor", fogColor);
                        texturedShader.setUniform1i("uAlbedoTex", 0);
                        texturedShader.setUniformMatrix4f("uModel", entityModel);
                        heroKnightGlb.render();
                        shader.bind();
                    } else {
                        shader.setUniform1i("uUnlit", 0);
                        shader.setUniformMatrix4f("uModel", entityModel);
                        localHeroMesh.render();
                    }
                }

                shader.unbind();

                // 4. HUD 2D Dark-Gold Estilo AVATARA (CP, Nametags, Quest Guide, Target Lock, Modais [C/I/M])
                camera.getProjectionMatrix().mul(viewMatrix, viewProjection);
                hudRenderer.render(
                        window.getWidth(),
                        window.getHeight(),
                        playerName,
                        tcpClient != null && tcpClient.isConnected(),
                        worldState,
                        hudState,
                        autoCombat,
                        activeMode,
                        viewProjection,
                        modalManager,
                        selectedTarget,
                        window.mouseX(),
                        window.mouseY()
                );

                window.endFrame();
            }
        } finally {
            if (tcpClient != null) {
                tcpClient.close();
            }
        }
    }

    private static void toggleAutoCombatWithFeedback(
            AutoCombatController autoCombat,
            AvataraInteractionController avataraInteraction,
            HudState hudState
    ) {
        boolean active = autoCombat.toggle();
        if (active) {
            avataraInteraction.cancelClickMovement();
        }
        String msg = active
                ? "[AUTO] Combate Automatico ATIVADO! (WASD cancela)"
                : "[AUTO] Combate Automatico DESATIVADO.";
        hudState.pushLog(HudState.LogKind.SYSTEM, msg);
        System.out.println(msg);
    }

    private static String formatWindowTitle(
            String baseTitle,
            OrbitalCamera.Mode mode,
            Packet.PlayerProgression prog,
            boolean autoCombatOn
    ) {
        String camLabel = switch (mode) {
            case AVATARA_QUARTER -> "Avatara 2.5D [V]";
            case TOP_DOWN_ARCADE -> "Top-Down [V]";
            case FREE_ORBITAL -> "Livre 3D [V]";
        };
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

    private static void drainNetworkPackets(
            MmoTcpClient tcpClient,
            ClientWorldState worldState,
            HudState hudState,
            HudModalManager modalManager,
            CombatVfxManager vfxManager
    ) {
        Packet packet;
        while ((packet = tcpClient.pollPacket()) != null) {
            int prevLocalHp = -1;
            if (packet instanceof Packet.EntityVitals vitals
                    && vitals.entityId().equals(worldState.localPlayerId())) {
                VisualEntity local = worldState.localPlayer();
                if (local != null && local.hasVitals()) {
                    prevLocalHp = local.currentHp();
                }
            }
            worldState.applyPacket(packet);
            switch (packet) {
                case Packet.LoginSuccess login -> {
                    hudState.pushLog(HudState.LogKind.SYSTEM, "Bem-vindo! Clique no chao p/ mover ou [C] Avatar | [I] Forja | [M] Mercado");
                    System.out.println(
                            "[mmo-client] Login confirmado: entityId=" + login.playerEntityId()
                                    + " tick=" + login.serverTick()
                    );
                }
                case Packet.EntityVitals vitals -> {
                    if (prevLocalHp > 0 && vitals.currentHp() > prevLocalHp) {
                        VisualEntity local = worldState.localPlayer();
                        if (local != null) {
                            int gained = vitals.currentHp() - prevLocalHp;
                            hudState.spawnFloatingText(
                                    local.renderX(),
                                    2.05f,
                                    local.renderZ(),
                                    "+" + gained + " HP",
                                    0.32f, 0.98f, 0.46f
                            );
                            if (gained >= 25) {
                                vfxManager.spawn(CombatVfxManager.VfxStyle.EMERALD_HEAL,
                                        local.renderX(), local.renderY(), local.renderZ(), 0.45f, 1.55f, 0.60f, 3.0f);
                            }
                        }
                    }
                }
                case Packet.EntitySpawn spawn -> System.out.println(
                        "[mmo-client] Spawn " + spawn.entityType() + " '" + spawn.name()
                                + "' em (" + spawn.x() + ", " + spawn.y() + ", " + spawn.z() + ")"
                );
                case Packet.EntityDespawn despawn -> System.out.println(
                        "[mmo-client] Despawn entityId=" + despawn.entityId()
                );
                case Packet.CombatHit hit -> {
                    boolean localAttacker = hit.attackerEntityId().equals(worldState.localPlayerId());
                    if (localAttacker) {
                        hudState.triggerSkillCooldown(hit.skillId());
                    }
                    VisualEntity atk = worldState.findEntity(hit.attackerEntityId());
                    VisualEntity tgt = worldState.findEntity(hit.targetEntityId());
                    if (tgt != null) {
                        float popupY = tgt.isBoss() ? 2.65f : 1.75f;
                        boolean isSkillHit = hit.skillId() > 0;
                        String dmgLabel = isSkillHit ? ("-" + hit.damage() + "!") : ("-" + hit.damage());
                        if (tgt.isLocalPlayer()) {
                            hudState.spawnFloatingText(tgt.renderX(), popupY, tgt.renderZ(), dmgLabel, 1.0f, 0.28f, 0.28f);
                            vfxManager.spawn(CombatVfxManager.VfxStyle.CRIMSON_BOSS,
                                    tgt.renderX(), tgt.renderY(), tgt.renderZ(), 0.40f, 1.35f, 0.35f, -3.5f);
                        } else if (isSkillHit) {
                            hudState.spawnFloatingText(tgt.renderX(), popupY, tgt.renderZ(), dmgLabel, 1.0f, 0.86f, 0.22f);
                            vfxManager.spawn(CombatVfxManager.VfxStyle.ARCANE_BURST,
                                    tgt.renderX(), tgt.renderY(), tgt.renderZ(), 0.50f, tgt.isBoss() ? 2.85f : 1.95f, 0.48f, 5.5f);
                        } else {
                            hudState.spawnFloatingText(tgt.renderX(), popupY, tgt.renderZ(), dmgLabel, 1.0f, 0.98f, 0.92f);
                            vfxManager.spawn(CombatVfxManager.VfxStyle.GOLD_SLASH,
                                    tgt.renderX(), tgt.renderY(), tgt.renderZ(), 0.42f, tgt.isBoss() ? 2.15f : 1.38f, 0.34f, 4.0f);
                        }
                    }
                    String atkName = atk != null ? atk.name() : "Entidade";
                    String tgtName = tgt != null ? tgt.name() : "Alvo";
                    String line = atkName + " -> " + tgtName + " -" + hit.damage() + " HP (" + hit.targetRemainingHp() + ")";
                    hudState.pushLog(HudState.LogKind.COMBAT, line);
                    System.out.println("[COMBATE] " + line);
                }
                case Packet.ChatMessage chat -> {
                    modalManager.onServerMessage(chat.message());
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
            AvataraInteractionController avataraInteraction,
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

        // Prioriza o monstro selecionado por clique se estiver no alcance; senao o mais proximo
        VisualEntity locked = avataraInteraction.resolveSelectedTarget(worldState);
        VisualEntity target = null;
        VisualEntity local = worldState.localPlayer();
        if (locked != null && locked.entityType() == EntityType.MONSTER && local != null) {
            float dx = locked.renderX() - local.renderX();
            float dz = locked.renderZ() - local.renderZ();
            if ((dx * dx + dz * dz) <= (CLIENT_TARGET_SCAN_RANGE * CLIENT_TARGET_SCAN_RANGE)) {
                target = locked;
            }
        }
        if (target == null) {
            target = worldState.findNearestMonster(CLIENT_TARGET_SCAN_RANGE);
        }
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
        if (window.isKeyPressed(GLFW_KEY_Q)) {
            VisualEntity local = worldState.localPlayer();
            if (local != null && local.hasVitals() && local.currentHp() < local.maxHp()) {
                tcpClient.send(new Packet.InteractRequest(local.entityId()));
                return true;
            }
        }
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
            Mesh oreVeinMesh,
            Mesh bossChestMesh
    ) {
        if (entity.isLocalPlayer()) {
            return localHeroMesh;
        }
        return switch (entity.entityType()) {
            case PLAYER -> remoteHeroMesh;
            case MONSTER -> goblinMesh;
            case NPC -> npcMesh;
            case RESOURCE_NODE -> entity.isBossChest() ? bossChestMesh : oreVeinMesh;
        };
    }

    private static TexturedMesh selectTexturedAvatarOrEntityGlb(
            VisualEntity entity,
            String localClassLabel,
            TexturedMesh goblinGlb,
            TexturedMesh adventurerGlb,
            TexturedMesh knightGlb,
            TexturedMesh arcanistGlb,
            TexturedMesh blacksmithGlb,
            TexturedMesh legendaryGlb,
            TexturedMesh bossChestGlb
    ) {
        return switch (entity.entityType()) {
            case MONSTER -> goblinGlb;
            case NPC -> blacksmithGlb;
            case RESOURCE_NODE -> entity.isBossChest() ? bossChestGlb : null;
            case PLAYER -> {
                if (!entity.isLocalPlayer()) {
                    yield knightGlb != null ? knightGlb : adventurerGlb;
                }
                String cls = localClassLabel != null ? localClassLabel : "APRENDIZ";
                if (cls.contains("LENDARIO")) {
                    yield legendaryGlb != null ? legendaryGlb : blacksmithGlb;
                }
                if (cls.contains("FERREIRO")) {
                    yield blacksmithGlb;
                }
                if (cls.contains("ARCANISTA")) {
                    yield arcanistGlb;
                }
                if (cls.contains("GUERREIRO")) {
                    yield knightGlb;
                }
                yield adventurerGlb;
            }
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

    private static GlbScene tryLoadGlbScene(String resourcePath) {
        if (MmoClientMain.class.getResource(resourcePath) == null) {
            return null;
        }
        try {
            List<GlbModelData> parts = GlbModelLoader.loadSceneFromResource(resourcePath);
            GlbScene scene = new GlbScene(parts);
            System.out.println(
                    "[mmo-client] Mapa 3D GLB carregado: " + resourcePath + " (" + scene.partCount() + " malhas)"
            );
            return scene;
        } catch (Exception e) {
            System.err.println(
                    "[mmo-client] Aviso: falha ao carregar mapa " + resourcePath
                            + " (" + e.getMessage() + "). Usando terreno procedural."
            );
            return null;
        }
    }

    private static String loadOrCreatePlayerName() {
        try {
            if (Files.isRegularFile(PROFILE_FILE)) {
                String saved = Files.readString(PROFILE_FILE, StandardCharsets.UTF_8).trim();
                if (!saved.isBlank() && saved.length() <= 24) {
                    return saved;
                }
            }
            String defaultName = "Heroi";
            Files.writeString(PROFILE_FILE, defaultName + System.lineSeparator(), StandardCharsets.UTF_8);
            return defaultName;
        } catch (IOException ignored) {
            return "Heroi";
        }
    }
}