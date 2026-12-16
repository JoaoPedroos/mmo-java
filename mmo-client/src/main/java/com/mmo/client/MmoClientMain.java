package com.mmo.client;

import com.mmo.client.engine.EngineWindow;
import com.mmo.client.engine.camera.OrbitalCamera;
import com.mmo.client.engine.graphics.Mesh;
import com.mmo.client.engine.graphics.MeshData;
import com.mmo.client.engine.graphics.ShaderProgram;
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

        String windowTitle = tcpClient != null
                ? "MMO Engine 3D - Sprint 3 (" + playerName + " @ " + host + ":" + port + ")"
                : "MMO Engine 3D - Sprint 3 (Preview Offline)";

        try (EngineWindow window = new EngineWindow(1280, 720, windowTitle, camera);
             ShaderProgram shader = ShaderProgram.createBasicColorShader();
             Mesh gridMesh = new Mesh(MeshData.createGrid(40, 1.0f));
             Mesh localPlayerMesh = new Mesh(MeshData.createColoredBox(0.9f, 1.8f, 0.9f, 0.20f, 0.65f, 0.95f));
             Mesh remotePlayerMesh = new Mesh(MeshData.createColoredBox(0.9f, 1.8f, 0.9f, 0.95f, 0.78f, 0.20f));
             Mesh monsterMesh = new Mesh(MeshData.createColoredBox(0.8f, 1.3f, 0.8f, 0.25f, 0.75f, 0.25f));
             Mesh npcMesh = new Mesh(MeshData.createColoredBox(0.9f, 1.8f, 0.9f, 0.65f, 0.45f, 0.85f));
             Mesh pillarMesh = new Mesh(MeshData.createColoredBox(1.4f, 3.2f, 1.4f, 0.85f, 0.35f, 0.25f))) {

            Vector3f offlinePlayerPos = new Vector3f(0f, 0f, 0f);
            Vector3f forward = new Vector3f();
            Vector3f right = new Vector3f();
            Vector3f moveDir = new Vector3f();

            Matrix4f identityModel = new Matrix4f();
            Matrix4f entityModel = new Matrix4f();
            Matrix4f[] pillarModels = {
                    new Matrix4f().translate(6f, 0f, -6f),
                    new Matrix4f().translate(-8f, 0f, -5f),
                    new Matrix4f().translate(0f, 0f, -14f)
            };

            float inputSendTimer = 0.0f;
            boolean disconnectLogged = false;
            double lastTime = glfwGetTime();

            while (!window.shouldClose()) {
                double now = glfwGetTime();
                float deltaTime = (float) Math.min(now - lastTime, 0.1);
                lastTime = now;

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
                    updateOfflinePreviewMovement(window, camera, offlinePlayerPos, forward, right, moveDir, deltaTime);
                    camera.setTarget(offlinePlayerPos.x, offlinePlayerPos.y + 1.1f, offlinePlayerPos.z);
                }

                window.beginFrame();

                shader.bind();
                shader.setUniformMatrix4f("uView", camera.updateViewMatrix());
                shader.setUniformMatrix4f("uProjection", camera.getProjectionMatrix());

                // 1. Terreno em grid
                shader.setUniformMatrix4f("uModel", identityModel);
                gridMesh.render();

                // 2. Entidades sincronizadas (ou preview offline se servidor estiver parado)
                if (tcpClient != null) {
                    int entityCount = worldState.entityCount();
                    for (int i = 0; i < entityCount; i++) {
                        VisualEntity entity = worldState.entityAt(i);
                        entityModel.identity()
                                .translate(entity.renderX(), entity.renderY(), entity.renderZ())
                                .rotateY(entity.renderYaw());
                        shader.setUniformMatrix4f("uModel", entityModel);
                        selectMesh(entity, localPlayerMesh, remotePlayerMesh, monsterMesh, npcMesh).render();
                    }
                } else {
                    entityModel.identity().translate(offlinePlayerPos);
                    shader.setUniformMatrix4f("uModel", entityModel);
                    localPlayerMesh.render();
                }

                // 3. Pilares de referencia espacial no mundo
                for (Matrix4f pillarModel : pillarModels) {
                    shader.setUniformMatrix4f("uModel", pillarModel);
                    pillarMesh.render();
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

    private static void updateOfflinePreviewMovement(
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
        }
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
            Mesh localPlayerMesh,
            Mesh remotePlayerMesh,
            Mesh monsterMesh,
            Mesh npcMesh
    ) {
        if (entity.isLocalPlayer()) {
            return localPlayerMesh;
        }
        return switch (entity.entityType()) {
            case PLAYER -> remotePlayerMesh;
            case MONSTER -> monsterMesh;
            case NPC -> npcMesh;
        };
    }
}