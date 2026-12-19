package com.mmo.client;

import com.mmo.client.engine.EngineWindow;
import com.mmo.client.engine.camera.OrbitalCamera;
import com.mmo.client.engine.graphics.Mesh;
import com.mmo.client.engine.graphics.ShaderProgram;
import com.mmo.client.engine.graphics.StylizedModels;
import com.mmo.client.net.MmoTcpClient;
import com.mmo.client.world.ClientWorldState;
import com.mmo.client.world.VisualEntity;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;

import static org.lwjgl.glfw.GLFW.*;

public final class MmoClientMain {

    private static final float PLAYER_SPEED = 7.0f;
    private static final float INPUT_SEND_INTERVAL = 0.05f; // 20 Hz alinhado ao tick do servidor
    private static final float MOVE_LOOKAHEAD = PLAYER_SPEED * INPUT_SEND_INTERVAL * 1.5f;

    public static void main(String[] args) {
        String host = args.length >= 1 ? args[0] : MmoTcpClient.DEFAULT_HOST;
        int port = args.length >= 2 ? Integer.parseInt(args[1]) : MmoTcpClient.DEFAULT_PORT;
        String playerName = args.length >= 3
                ? args[2]
                : "Hero" + ThreadLocalRandom.current().nextInt(1000, 9999);

        OrbitalCamera camera = new OrbitalCamera();
        ClientWorldState worldState = new ClientWorldState();
        worldState.setLocalPlayerName(playerName);

        MmoTcpClient tcpClient = tryConnect(host, port, playerName);

        String baseTitle = tcpClient != null
                ? "MMO Engine 3D - Sprint 4 (" + playerName + " @ " + host + ":" + port + ")"
                : "MMO Engine 3D - Sprint 4 (Preview Offline)";

        try (EngineWindow window = new EngineWindow(1280, 720, formatWindowTitle(baseTitle, camera.getMode()), camera);
             ShaderProgram shader = ShaderProgram.createStylizedToonShader();
             Mesh terrainMesh = new Mesh(StylizedModels.createStarterTerrain(20, 2.0f));
             Mesh localHeroMesh = new Mesh(StylizedModels.createHeroMesh(true));
             Mesh remoteHeroMesh = new Mesh(StylizedModels.createHeroMesh(false));
             Mesh goblinMesh = new Mesh(StylizedModels.createGoblinMesh());
             Mesh npcMesh = new Mesh(StylizedModels.createNpcMesh());
             Mesh pillarMesh = new Mesh(StylizedModels.createRuinsPillarMesh());
             Mesh shadowMesh = new Mesh(StylizedModels.createContactShadow(0.62f))) {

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
            Matrix4f[] pillarModels = {
                    new Matrix4f().translate(6f, 0f, -6f),
                    new Matrix4f().translate(-8f, 0f, -5f),
                    new Matrix4f().translate(0f, 0f, -14f)
            };

            OrbitalCamera.Mode lastDisplayedMode = camera.getMode();
            float inputSendTimer = 0.0f;
            boolean disconnectLogged = false;
            double lastTime = glfwGetTime();

            System.out.println("[mmo-client] Controles: WASD mover | Botao Direito girar camera | Scroll zoom | Tecla V alternar Camera Livre / Top-Down Arcade");

            while (!window.shouldClose()) {
                double now = glfwGetTime();
                float deltaTime = (float) Math.min(now - lastTime, 0.1);
                lastTime = now;

                OrbitalCamera.Mode activeMode = camera.getMode();
                if (activeMode != lastDisplayedMode) {
                    window.setTitle(formatWindowTitle(baseTitle, activeMode));
                    lastDisplayedMode = activeMode;
                }

                if (tcpClient != null) {
                    drainNetworkPackets(tcpClient, worldState);
                    if (!tcpClient.isConnected() && !disconnectLogged) {
                        System.err.println("[mmo-client] Desconectado do servidor.");
                        disconnectLogged = true;
                    }

                    inputSendTimer += deltaTime;
                    if (tcpClient.isConnected() && inputSendTimer >= INPUT_SEND_INTERVAL) {
                        if (sendMoveIntentIfPressed(window, camera, worldState, tcpClient, forward, right, moveDir)) {
                            inputSendTimer = 0.0f;
                        } else {
                            inputSendTimer = INPUT_SEND_INTERVAL;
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

                // 3. Entidades sincronizadas + sombras de contato (ou preview offline)
                if (tcpClient != null) {
                    int entityCount = worldState.entityCount();

                    // 3a. Sombras de contato no chao (unlit para contraste nitido na camera de cima)
                    shader.setUniform1i("uUnlit", 1);
                    for (int i = 0; i < entityCount; i++) {
                        VisualEntity entity = worldState.entityAt(i);
                        float shadowScale = (entity.entityType() == EntityType.MONSTER) ? 0.85f : 1.0f;
                        shadowModel.identity()
                                .translate(entity.renderX(), entity.renderY(), entity.renderZ())
                                .scale(shadowScale, 1.0f, shadowScale);
                        shader.setUniformMatrix4f("uModel", shadowModel);
                        shadowMesh.render();
                    }

                    // 3b. Modelos 3D estilizados com cel-shading + animacao procedural de caminhada
                    shader.setUniform1i("uUnlit", 0);
                    for (int i = 0; i < entityCount; i++) {
                        VisualEntity entity = worldState.entityAt(i);
                        entityModel.identity()
                                .translate(entity.renderX(), entity.renderY() + entity.walkBobY(), entity.renderZ())
                                .rotateY(entity.renderYaw())
                                .rotateZ(entity.walkTiltZ());
                        shader.setUniformMatrix4f("uModel", entityModel);
                        selectMesh(entity, localHeroMesh, remoteHeroMesh, goblinMesh, npcMesh).render();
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
                window.endFrame();
            }
        } finally {
            if (tcpClient != null) {
                tcpClient.close();
            }
        }
    }

    private static String formatWindowTitle(String baseTitle, OrbitalCamera.Mode mode) {
        String label = (mode == OrbitalCamera.Mode.TOP_DOWN_ARCADE)
                ? "Camera: Top-Down Arcade [V]"
                : "Camera: Livre 3D [V]";
        return baseTitle + " | " + label;
    }

    private static MmoTcpClient tryConnect(String host, int port, String playerName) {
        try {
            MmoTcpClient client = MmoTcpClient.connect(host, port);
            client.send(new Packet.Handshake(MmoTcpClient.PROTOCOL_VERSION, playerName));
            System.out.println("[mmo-client] Conectado a " + host + ":" + port + " como " + playerName);
            return client;
        } catch (IOException e) {
            System.err.println(
                    "[mmo-client] Nao foi possivel conectar em " + host + ":" + port
                            + " (" + e.getMessage() + "). Iniciando em preview visual offline."
                            + " Para multiplayer, inicie antes: .\\gradlew.bat :mmo-server:run"
            );
            return null;
        }
    }

    private static void drainNetworkPackets(MmoTcpClient tcpClient, ClientWorldState worldState) {
        Packet packet;
        while ((packet = tcpClient.pollPacket()) != null) {
            worldState.applyPacket(packet);
            switch (packet) {
                case Packet.LoginSuccess login -> System.out.println(
                        "[mmo-client] Login confirmado: entityId=" + login.playerEntityId()
                                + " tick=" + login.serverTick()
                );
                case Packet.EntitySpawn spawn -> System.out.println(
                        "[mmo-client] Spawn " + spawn.entityType() + " '" + spawn.name()
                                + "' (" + spawn.entityId() + ") em ("
                                + spawn.x() + ", " + spawn.y() + ", " + spawn.z() + ")"
                );
                case Packet.EntityDespawn despawn -> System.out.println(
                        "[mmo-client] Despawn entityId=" + despawn.entityId()
                );
                case Packet.ChatMessage chat -> System.out.println(
                        "[CHAT] " + chat.sender() + ": " + chat.message()
                );
                default -> {
                }
            }
        }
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
            Mesh npcMesh
    ) {
        if (entity.isLocalPlayer()) {
            return localHeroMesh;
        }
        return switch (entity.entityType()) {
            case PLAYER -> remoteHeroMesh;
            case MONSTER -> goblinMesh;
            case NPC -> npcMesh;
        };
    }
}