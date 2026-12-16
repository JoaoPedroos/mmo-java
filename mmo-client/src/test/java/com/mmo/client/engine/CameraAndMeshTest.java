package com.mmo.client.engine;

import com.mmo.client.engine.camera.OrbitalCamera;
import com.mmo.client.engine.graphics.MeshData;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CameraAndMeshTest {

    @Test
    void shouldClampPitchAndZoomWithinSafeBounds() {
        OrbitalCamera camera = new OrbitalCamera();

        camera.rotate(0f, 10.0f);
        assertEquals(OrbitalCamera.MAX_PITCH_RAD, camera.getPitchRad(), 1e-5f);

        camera.rotate(0f, -20.0f);
        assertEquals(OrbitalCamera.MIN_PITCH_RAD, camera.getPitchRad(), 1e-5f);

        camera.zoom(-100.0f);
        assertEquals(OrbitalCamera.MIN_DISTANCE, camera.getDistance(), 1e-5f);

        camera.zoom(100.0f);
        assertEquals(OrbitalCamera.MAX_DISTANCE, camera.getDistance(), 1e-5f);
    }

    @Test
    void shouldComputeOrthogonalUnitForwardAndRightVectorsOnXZPlane() {
        OrbitalCamera camera = new OrbitalCamera();
        camera.rotate((float) Math.toRadians(37.0), 0f);

        Vector3f forward = camera.computeForwardXZ(new Vector3f());
        Vector3f right = camera.computeRightXZ(new Vector3f());

        assertEquals(0f, forward.y, 1e-5f);
        assertEquals(0f, right.y, 1e-5f);
        assertEquals(1f, forward.length(), 1e-5f);
        assertEquals(1f, right.length(), 1e-5f);
        assertEquals(0f, forward.dot(right), 1e-5f);
    }

    @Test
    void shouldOrbitAroundTargetCorrectly() {
        OrbitalCamera camera = new OrbitalCamera();
        camera.setTarget(10f, 2f, -5f);
        camera.updateViewMatrix();

        float distanceToTarget = camera.getPosition().distance(10f, 2f, -5f);
        assertEquals(camera.getDistance(), distanceToTarget, 1e-4f);
        assertTrue(camera.getPosition().y > 2f);
    }

    @Test
    void shouldGenerateValidGridAndBoxMeshes() {
        MeshData grid = MeshData.createGrid(10, 1.0f);
        assertEquals(MeshData.PrimitiveType.LINES, grid.primitiveType());
        assertEquals(grid.positions().length, grid.colors().length);
        assertEquals(21 * 4, grid.vertexCount());

        MeshData box = MeshData.createColoredBox(1f, 2f, 1f, 0.5f, 0.5f, 0.5f);
        assertEquals(MeshData.PrimitiveType.TRIANGLES, box.primitiveType());
        assertEquals(36, box.vertexCount());
    }

    @Test
    void shouldRejectInvalidMeshDimensions() {
        assertThrows(IllegalArgumentException.class, () -> MeshData.createGrid(0, 1.0f));
        assertThrows(IllegalArgumentException.class, () -> MeshData.createColoredBox(-1f, 1f, 1f, 1f, 1f, 1f));
    }
}