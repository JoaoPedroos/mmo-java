package com.mmo.client.engine.camera;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Camera orbital em 3a pessoa estilo Lineage 2 / Shaiya.
 * Reutiliza vetores e matrizes para evitar alocacoes no loop de renderizacao.
 */
public final class OrbitalCamera {

    public static final float MIN_PITCH_RAD = (float) Math.toRadians(8.0);
    public static final float MAX_PITCH_RAD = (float) Math.toRadians(80.0);
    public static final float MIN_DISTANCE = 3.5f;
    public static final float MAX_DISTANCE = 25.0f;

    private static final float FOV_RAD = (float) Math.toRadians(60.0);
    private static final float NEAR_PLANE = 0.1f;
    private static final float FAR_PLANE = 250.0f;

    private final Vector3f target = new Vector3f(0f, 1.0f, 0f);
    private final Vector3f position = new Vector3f();
    private final Vector3f up = new Vector3f(0f, 1f, 0f);

    private final Matrix4f viewMatrix = new Matrix4f();
    private final Matrix4f projectionMatrix = new Matrix4f();

    private float yawRad = 0.0f;
    private float pitchRad = (float) Math.toRadians(28.0);
    private float distance = 10.0f;

    public OrbitalCamera() {
        updateViewMatrix();
        updateProjectionMatrix(16.0f / 9.0f);
    }

    public void setTarget(float x, float y, float z) {
        this.target.set(x, y, z);
    }

    public void rotate(float deltaYawRad, float deltaPitchRad) {
        this.yawRad = (float) ((this.yawRad + deltaYawRad) % (Math.PI * 2.0));
        this.pitchRad = clamp(this.pitchRad + deltaPitchRad, MIN_PITCH_RAD, MAX_PITCH_RAD);
    }

    public void zoom(float deltaDistance) {
        this.distance = clamp(this.distance + deltaDistance, MIN_DISTANCE, MAX_DISTANCE);
    }

    public Matrix4f updateViewMatrix() {
        float horizontal = distance * (float) Math.cos(pitchRad);
        float vertical = distance * (float) Math.sin(pitchRad);

        position.set(
                target.x + horizontal * (float) Math.sin(yawRad),
                target.y + vertical,
                target.z + horizontal * (float) Math.cos(yawRad)
        );

        return viewMatrix.identity().lookAt(position, target, up);
    }

    public Matrix4f updateProjectionMatrix(float aspectRatio) {
        float safeAspect = (Float.isFinite(aspectRatio) && aspectRatio > 0f) ? aspectRatio : 1.0f;
        return projectionMatrix.identity().perspective(FOV_RAD, safeAspect, NEAR_PLANE, FAR_PLANE);
    }

    public Vector3f computeForwardXZ(Vector3f dest) {
        return dest.set(-(float) Math.sin(yawRad), 0f, -(float) Math.cos(yawRad)).normalize();
    }

    public Vector3f computeRightXZ(Vector3f dest) {
        return dest.set((float) Math.cos(yawRad), 0f, -(float) Math.sin(yawRad)).normalize();
    }

    public Vector3f getPosition() {
        return position;
    }

    public Matrix4f getViewMatrix() {
        return viewMatrix;
    }

    public Matrix4f getProjectionMatrix() {
        return projectionMatrix;
    }

    public float getYawRad() {
        return yawRad;
    }

    public float getPitchRad() {
        return pitchRad;
    }

    public float getDistance() {
        return distance;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}