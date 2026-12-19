package com.mmo.client.engine;

import com.mmo.client.engine.camera.OrbitalCamera;
import com.mmo.client.engine.graphics.MeshData;
import com.mmo.client.engine.graphics.StylizedModels;
import com.mmo.client.world.VisualEntity;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StylizedVisualsTest {

    @Test
    void shouldToggleBetweenFreeOrbitalAndTopDownArcadeSmoothlyPreservingFreeState() {
        OrbitalCamera camera = new OrbitalCamera();
        assertEquals(OrbitalCamera.Mode.FREE_ORBITAL, camera.getMode());

        camera.rotate(0.75f, 0.15f);
        float savedYaw = camera.getYawRad();
        float savedPitch = camera.getPitchRad();

        // Alterna para Top-Down Arcade
        assertEquals(OrbitalCamera.Mode.TOP_DOWN_ARCADE, camera.toggleMode());
        for (int i = 0; i < 120; i++) {
            camera.update(1.0f / 60.0f);
        }
        assertEquals(OrbitalCamera.TOP_DOWN_PITCH_RAD, camera.getPitchRad(), 1e-2f);
        assertEquals(OrbitalCamera.TOP_DOWN_YAW_RAD, camera.getYawRad(), 1e-2f);
        assertEquals(OrbitalCamera.TOP_DOWN_DEFAULT_DISTANCE, camera.getDistance(), 0.05f);

        // No modo Top-Down, yaw (-45..+45) e pitch (40..76) ajustam com limites seguros
        camera.rotate(2.0f, 5.0f);
        assertEquals(OrbitalCamera.TOP_DOWN_MAX_YAW_RAD, camera.getYawRad(), 1e-4f);
        assertEquals(OrbitalCamera.TOP_DOWN_MAX_PITCH_RAD, camera.getPitchRad(), 1e-4f);

        camera.rotate(-5.0f, -5.0f);
        assertEquals(OrbitalCamera.TOP_DOWN_MIN_YAW_RAD, camera.getYawRad(), 1e-4f);
        assertEquals(OrbitalCamera.TOP_DOWN_MIN_PITCH_RAD, camera.getPitchRad(), 1e-4f);

        // Zoom continua funcionando dentro dos limites do modo Top-Down
        camera.zoom(-50.0f);
        assertEquals(OrbitalCamera.TOP_DOWN_MIN_DISTANCE, camera.getDistance(), 1e-4f);
        camera.zoom(50.0f);
        assertEquals(OrbitalCamera.TOP_DOWN_MAX_DISTANCE, camera.getDistance(), 1e-4f);

        // Volta para Free Orbital e restaura angulos originais do jogador
        assertEquals(OrbitalCamera.Mode.FREE_ORBITAL, camera.toggleMode());
        for (int i = 0; i < 120; i++) {
            camera.update(1.0f / 60.0f);
        }
        assertEquals(savedYaw, camera.getYawRad(), 1e-2f);
        assertEquals(savedPitch, camera.getPitchRad(), 1e-2f);
    }

    @Test
    void shouldIgnoreNonFiniteCameraInputs() {
        OrbitalCamera camera = new OrbitalCamera();
        float initialYaw = camera.getYawRad();
        float initialPitch = camera.getPitchRad();
        float initialDistance = camera.getDistance();

        camera.rotate(Float.NaN, Float.POSITIVE_INFINITY);
        camera.zoom(Float.NEGATIVE_INFINITY);
        camera.update(Float.NaN);
        camera.update(-1.0f);

        assertEquals(initialYaw, camera.getYawRad(), 1e-6f);
        assertEquals(initialPitch, camera.getPitchRad(), 1e-6f);
        assertEquals(initialDistance, camera.getDistance(), 1e-6f);
    }

    @Test
    void shouldBuildValidStylizedMeshesWithFiniteUnitNormalsAndCoherentScale() {
        MeshData terrain = StylizedModels.createStarterTerrain(10, 2.0f);
        MeshData shadow = StylizedModels.createContactShadow(0.6f);
        MeshData localHero = StylizedModels.createHeroMesh(true);
        MeshData remoteHero = StylizedModels.createHeroMesh(false);
        MeshData goblin = StylizedModels.createGoblinMesh();
        MeshData npc = StylizedModels.createNpcMesh();
        MeshData oreVein = StylizedModels.createOreVeinMesh();
        MeshData bossChest = StylizedModels.createBossChestMesh();
        MeshData pillar = StylizedModels.createRuinsPillarMesh();
        MeshData tree = StylizedModels.createTreeMesh();
        MeshData forge = StylizedModels.createForgeAnvilMesh();

        for (MeshData mesh : List.of(terrain, shadow, localHero, remoteHero, goblin, npc, oreVein, bossChest, pillar, tree, forge)) {
            assertEquals(MeshData.PrimitiveType.TRIANGLES, mesh.primitiveType());
            assertTrue(mesh.vertexCount() > 0);
            assertEquals(0, mesh.vertexCount() % 3);
            assertEquals(mesh.positions().length, mesh.colors().length);
            assertEquals(mesh.positions().length, mesh.normals().length);

            float[] pos = mesh.positions();
            float[] col = mesh.colors();
            float[] norm = mesh.normals();
            for (int i = 0; i < pos.length; i += 3) {
                assertTrue(Float.isFinite(pos[i]) && Float.isFinite(pos[i + 1]) && Float.isFinite(pos[i + 2]));
                assertTrue(col[i] >= 0f && col[i] <= 1f);
                assertTrue(col[i + 1] >= 0f && col[i + 1] <= 1f);
                assertTrue(col[i + 2] >= 0f && col[i + 2] <= 1f);

                float nLen = (float) Math.sqrt(
                        (norm[i] * norm[i]) + (norm[i + 1] * norm[i + 1]) + (norm[i + 2] * norm[i + 2])
                );
                assertEquals(1.0f, nLen, 1e-4f, "Normal deve ser unitaria");
            }
        }

        // Heroi deve ser mais alto que o Goblin (proporcao RPG coerente)
        float heroHeight = maxY(localHero);
        float goblinHeight = maxY(goblin);
        assertTrue(heroHeight > goblinHeight, "Heroi deve ser mais alto que o Goblin");
        assertTrue(goblinHeight >= 1.1f && goblinHeight <= 1.4f, "Altura do Goblin fora da escala esperada: " + goblinHeight);
    }

    @Test
    void shouldRejectInvalidTerrainAndShadowParameters() {
        assertThrows(IllegalArgumentException.class, () -> StylizedModels.createStarterTerrain(0, 2.0f));
        assertThrows(IllegalArgumentException.class, () -> StylizedModels.createStarterTerrain(5, -1.0f));
        assertThrows(IllegalArgumentException.class, () -> StylizedModels.createContactShadow(0.0f));
        assertThrows(IllegalArgumentException.class, () -> StylizedModels.createContactShadow(Float.NaN));
    }

    @Test
    void shouldAnimateWalkBobbingWhileMovingAndDecayToZeroWhenStopped() {
        VisualEntity entity = new VisualEntity(
                UUID.randomUUID(),
                EntityType.MONSTER,
                "Goblin",
                EntityState.ACTIVE,
                false,
                0f, 0f, 0f, 0f
        );

        assertEquals(0.0f, entity.walkBlend(), 1e-6f);
        assertEquals(0.0f, entity.walkBobY(), 1e-6f);

        // Simula movimento continuo recebido do servidor
        entity.applyAuthoritativeTarget(4.0f, 0f, 0f, 1.57f);
        boolean sawBobbing = false;
        for (int i = 0; i < 20; i++) {
            entity.interpolate(1.0f / 60.0f);
            if (entity.walkBobY() > 0.01f) {
                sawBobbing = true;
            }
        }
        assertTrue(sawBobbing, "Entidade em movimento deveria apresentar animacao procedural de bobbing");

        // Ao parar, a animacao deve decair de volta para zero
        for (int i = 0; i < 180; i++) {
            entity.interpolate(1.0f / 60.0f);
        }
        assertEquals(0.0f, entity.walkBlend(), 1e-3f);
        assertEquals(0.0f, entity.walkBobY(), 1e-3f);
    }

    private static float maxY(MeshData mesh) {
        float max = Float.NEGATIVE_INFINITY;
        float[] pos = mesh.positions();
        for (int i = 1; i < pos.length; i += 3) {
            max = Math.max(max, pos[i]);
        }
        return max;
    }
}
