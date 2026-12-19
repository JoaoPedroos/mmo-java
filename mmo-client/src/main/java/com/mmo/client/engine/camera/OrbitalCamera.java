package com.mmo.client.engine.camera;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Camera 3a pessoa com suporte a dois modos alternaveis (tecla V):
 * - FREE_ORBITAL: camera livre 3D estilo Lineage 2 / Shaiya / Avatara livre.
 * - TOP_DOWN_ARCADE: camera elevada estilo arcade/2.5D (Avatara / Ragnarok / Albion).
 *
 * Reutiliza vetores e matrizes para evitar alocacoes no loop de renderizacao.
 */
public final class OrbitalCamera {

    public enum Mode {
        FREE_ORBITAL,
        TOP_DOWN_ARCADE
    }

    public static final float MIN_PITCH_RAD = (float) Math.toRadians(8.0);
    public static final float MAX_PITCH_RAD = (float) Math.toRadians(80.0);
    public static final float MIN_DISTANCE = 3.5f;
    public static final float MAX_DISTANCE = 25.0f;

    public static final float TOP_DOWN_PITCH_RAD = (float) Math.toRadians(58.0);
    public static final float TOP_DOWN_MIN_PITCH_RAD = (float) Math.toRadians(40.0);
    public static final float TOP_DOWN_MAX_PITCH_RAD = (float) Math.toRadians(76.0);
    public static final float TOP_DOWN_YAW_RAD = 0.0f;
    public static final float TOP_DOWN_MIN_YAW_RAD = (float) Math.toRadians(-45.0);
    public static final float TOP_DOWN_MAX_YAW_RAD = (float) Math.toRadians(45.0);
    public static final float TOP_DOWN_DEFAULT_DISTANCE = 15.5f;
    public static final float TOP_DOWN_MIN_DISTANCE = 9.0f;
    public static final float TOP_DOWN_MAX_DISTANCE = 25.0f;

    private static final float FREE_FOV_RAD = (float) Math.toRadians(60.0);
    private static final float TOP_DOWN_FOV_RAD = (float) Math.toRadians(42.0);
    private static final float TRANSITION_RATE = 10.0f;
    private static final float NEAR_PLANE = 0.1f;
    private static final float FAR_PLANE = 250.0f;
    private static final float PI = (float) Math.PI;
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private final Vector3f target = new Vector3f(0f, 1.0f, 0f);
    private final Vector3f position = new Vector3f();
    private final Vector3f up = new Vector3f(0f, 1f, 0f);

    private final Matrix4f viewMatrix = new Matrix4f();
    private final Matrix4f projectionMatrix = new Matrix4f();

    private Mode mode = Mode.FREE_ORBITAL;
    private float aspectRatio = 16.0f / 9.0f;

    // Estado desejado do modo livre (preservado ao alternar modos)
    private float freeYawRad = 0.0f;
    private float freePitchRad = (float) Math.toRadians(28.0);
    private float freeDistance = 10.0f;

    // Orientacao, inclinacao e distancia configuraveis no modo top-down (dentro de limites seguros)
    private float topDownYawRad = TOP_DOWN_YAW_RAD;
    private float topDownPitchRad = TOP_DOWN_PITCH_RAD;
    private float topDownDistance = TOP_DOWN_DEFAULT_DISTANCE;

    // Estado ativo/renderizado (interpolado suavemente nas trocas de modo)
    private float yawRad = freeYawRad;
    private float pitchRad = freePitchRad;
    private float distance = freeDistance;
    private float fovRad = FREE_FOV_RAD;

    public OrbitalCamera() {
        updateViewMatrix();
        updateProjectionMatrix(aspectRatio);
    }

    public Mode getMode() {
        return mode;
    }

    public void setMode(Mode newMode) {
        if (newMode == null || newMode == this.mode) {
            return;
        }
        this.mode = newMode;
    }

    public Mode toggleMode() {
        this.mode = (this.mode == Mode.FREE_ORBITAL) ? Mode.TOP_DOWN_ARCADE : Mode.FREE_ORBITAL;
        return this.mode;
    }

    public void setTarget(float x, float y, float z) {
        this.target.set(x, y, z);
    }

    public void rotate(float deltaYawRad, float deltaPitchRad) {
        if (!Float.isFinite(deltaYawRad) || !Float.isFinite(deltaPitchRad)) {
            return;
        }
        if (mode == Mode.TOP_DOWN_ARCADE) {
            // Modo arcade permite girar lateralmente (-45..+45) e inclinar cima/baixo (40..76) com limites
            this.topDownYawRad = clamp(this.topDownYawRad + deltaYawRad, TOP_DOWN_MIN_YAW_RAD, TOP_DOWN_MAX_YAW_RAD);
            this.topDownPitchRad = clamp(this.topDownPitchRad + deltaPitchRad, TOP_DOWN_MIN_PITCH_RAD, TOP_DOWN_MAX_PITCH_RAD);
            this.yawRad = this.topDownYawRad;
            this.pitchRad = this.topDownPitchRad;
            return;
        }
        this.freeYawRad = normalizeAngle(this.freeYawRad + deltaYawRad);
        this.freePitchRad = clamp(this.freePitchRad + deltaPitchRad, MIN_PITCH_RAD, MAX_PITCH_RAD);
        this.yawRad = this.freeYawRad;
        this.pitchRad = this.freePitchRad;
    }

    public void zoom(float deltaDistance) {
        if (!Float.isFinite(deltaDistance)) {
            return;
        }
        if (mode == Mode.TOP_DOWN_ARCADE) {
            this.topDownDistance = clamp(this.topDownDistance + deltaDistance, TOP_DOWN_MIN_DISTANCE, TOP_DOWN_MAX_DISTANCE);
            this.distance = this.topDownDistance;
        } else {
            this.freeDistance = clamp(this.freeDistance + deltaDistance, MIN_DISTANCE, MAX_DISTANCE);
            this.distance = this.freeDistance;
        }
    }

    /**
     * Interpola suavemente angulo, distancia e FOV ao alternar entre camera livre e top-down.
     */
    public void update(float deltaTime) {
        if (!Float.isFinite(deltaTime) || deltaTime <= 0.0f) {
            return;
        }
        float desiredYaw = (mode == Mode.TOP_DOWN_ARCADE) ? topDownYawRad : freeYawRad;
        float desiredPitch = (mode == Mode.TOP_DOWN_ARCADE) ? topDownPitchRad : freePitchRad;
        float desiredDistance = (mode == Mode.TOP_DOWN_ARCADE) ? topDownDistance : freeDistance;
        float desiredFov = (mode == Mode.TOP_DOWN_ARCADE) ? TOP_DOWN_FOV_RAD : FREE_FOV_RAD;

        float alpha = Math.min(1.0f, 1.0f - (float) Math.exp(-TRANSITION_RATE * deltaTime));

        float yawDiff = wrapAngleDiff(desiredYaw - yawRad);
        yawRad = Math.abs(yawDiff) <= 1e-4f ? desiredYaw : normalizeAngle(yawRad + yawDiff * alpha);
        pitchRad = Math.abs(desiredPitch - pitchRad) <= 1e-4f ? desiredPitch : pitchRad + (desiredPitch - pitchRad) * alpha;
        distance = Math.abs(desiredDistance - distance) <= 1e-3f ? desiredDistance : distance + (desiredDistance - distance) * alpha;

        float prevFov = fovRad;
        fovRad = Math.abs(desiredFov - fovRad) <= 1e-4f ? desiredFov : fovRad + (desiredFov - fovRad) * alpha;
        if (Math.abs(fovRad - prevFov) > 1e-6f) {
            updateProjectionMatrix(aspectRatio);
        }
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
        this.aspectRatio = (Float.isFinite(aspectRatio) && aspectRatio > 0f) ? aspectRatio : 1.0f;
        return projectionMatrix.identity().perspective(fovRad, this.aspectRatio, NEAR_PLANE, FAR_PLANE);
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

    public float getFovRad() {
        return fovRad;
    }

    private static float wrapAngleDiff(float diff) {
        float wrapped = diff % TWO_PI;
        if (wrapped > PI) {
            wrapped -= TWO_PI;
        } else if (wrapped < -PI) {
            wrapped += TWO_PI;
        }
        return wrapped;
    }

    private static float normalizeAngle(float angle) {
        float normalized = angle % TWO_PI;
        if (normalized > PI) {
            normalized -= TWO_PI;
        } else if (normalized < -PI) {
            normalized += TWO_PI;
        }
        return normalized;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}