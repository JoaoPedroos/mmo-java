package com.mmo.client;

import com.mmo.client.engine.EngineWindow;
import com.mmo.client.engine.camera.OrbitalCamera;
import com.mmo.client.engine.graphics.Mesh;
import com.mmo.client.engine.graphics.MeshData;
import com.mmo.client.engine.graphics.ShaderProgram;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static org.lwjgl.glfw.GLFW.*;

public final class MmoClientMain {

    private static final float PLAYER_SPEED = 7.0f;

    public static void main(String[] args) {
        OrbitalCamera camera = new OrbitalCamera();

        try (EngineWindow window = new EngineWindow(1280, 720, "MMO Engine 3D - Sprint 2", camera);
             ShaderProgram shader = ShaderProgram.createBasicColorShader();
             Mesh gridMesh = new Mesh(MeshData.createGrid(40, 1.0f));
             Mesh playerMesh = new Mesh(MeshData.createColoredBox(0.9f, 1.8f, 0.9f, 0.20f, 0.65f, 0.95f));
             Mesh pillarMesh = new Mesh(MeshData.createColoredBox(1.4f, 3.2f, 1.4f, 0.85f, 0.35f, 0.25f))) {

            Vector3f playerPos = new Vector3f(0f, 0f, 0f);
            Vector3f forward = new Vector3f();
            Vector3f right = new Vector3f();
            Vector3f moveDir = new Vector3f();

            Matrix4f identityModel = new Matrix4f();
            Matrix4f playerModel = new Matrix4f();
            Matrix4f[] pillarModels = {
                    new Matrix4f().translate(6f, 0f, -6f),
                    new Matrix4f().translate(-8f, 0f, -5f),
                    new Matrix4f().translate(0f, 0f, -14f)
            };

            double lastTime = glfwGetTime();

            while (!window.shouldClose()) {
                double now = glfwGetTime();
                float deltaTime = (float) Math.min(now - lastTime, 0.1);
                lastTime = now;

                updatePlayerMovement(window, camera, playerPos, forward, right, moveDir, deltaTime);
                camera.setTarget(playerPos.x, playerPos.y + 1.1f, playerPos.z);

                window.beginFrame();

                shader.bind();
                shader.setUniformMatrix4f("uView", camera.updateViewMatrix());
                shader.setUniformMatrix4f("uProjection", camera.getProjectionMatrix());

                // 1. Terreno em grid
                shader.setUniformMatrix4f("uModel", identityModel);
                gridMesh.render();

                // 2. Personagem placeholder
                playerModel.identity().translate(playerPos);
                shader.setUniformMatrix4f("uModel", playerModel);
                playerMesh.render();

                // 3. Pilares de referencia espacial no mundo
                for (Matrix4f pillarModel : pillarModels) {
                    shader.setUniformMatrix4f("uModel", pillarModel);
                    pillarMesh.render();
                }

                shader.unbind();
                window.endFrame();
            }
        }
    }

    private static void updatePlayerMovement(
            EngineWindow window,
            OrbitalCamera camera,
            Vector3f playerPos,
            Vector3f forward,
            Vector3f right,
            Vector3f moveDir,
            float deltaTime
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

        if (moveDir.lengthSquared() > 0.0001f) {
            moveDir.normalize().mul(PLAYER_SPEED * deltaTime);
            playerPos.add(moveDir);
        }
    }
}