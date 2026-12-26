package com.mmo.client.engine.camera;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Camera 3a pessoa com suporte a tres modos alternaveis (tecla V / botao CAM):
 * - AVATARA_QUARTER: camera 2.5D isometrica/quarter-view inclinada (40 graus, FOV 38 graus, rotacao 360) estilo AVATARA / Lost Ark.
 * - FREE_ORBITAL: camera livre 3D nas costas do heroi estilo MIR4 / Lineage 2 / Shaiya.
 * - TOP_DOWN_ARCADE: camera tatica elevada estilo arcade/Ragnarok.
 *
 * Reutiliza vetores e matrizes pre-alocados para zero alocacao no loop de renderizacao.
 */
public final class OrbitalCamera {

    public enum Mode {
        FREE_ORBITAL,
        TOP_DOWN_ARCADE,
        AVATARA_QUARTER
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

    public static final float AVATARA_PITCH_RAD = (float) Math.toRadians(40.0);
    public static final float AVATARA_MIN_PITCH_RAD = (float) Math.toRadians(24.0);
    public static final float AVATARA_MAX_PITCH_RAD = (float) Math.toRadians(64.0);
    public static final float AVATARA_DEFAULT_YAW_RAD = 0.42f;
    public static final float AVATARA_DEFAULT_DISTANCE = 14.5f;
    public static final float AVATARA_MIN_DISTANCE = 7.0f;
    public static final float AVATARA_MAX_DISTANCE = 23.5f;

    private static final float FREE_FOV_RAD = (float) Math.toRadians(58.0);
    private static final float TOP_DOWN_FOV_RAD = (float) Math.toRadians(42.0);
    private static final float AVATARA_FOV_RAD = (float) Math.toRadians(38.0);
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
    private final Matrix4f invViewProj = new Matrix4f();
    private final Vector4f rayNear = new Vector4f();
    private final Vector4f rayFar = new Vector4f();

    private Mode mode = Mode.FREE_ORBITAL;
    private float aspectRatio = 16.0f / 9.0f;

    // Estado desejado do modo livre (preservado ao alternar modos)
    private float freeYawRad = 0.0f;
    private float freePitchRad = (float) Math.toRadians(26.0);
    private float freeDistance = 9.5f;

    // Estado do modo Top-Down Arcade
    private float topDownYawRad = TOP_DOWN_YAW_RAD;
    private float topDownPitchRad = TOP_DOWN_PITCH_RAD;
    private float topDownDistance = TOP_DOWN_DEFAULT_DISTANCE;

    // Estado do modo Avatara Quarter-View (2.5D Action RPG com rotacao 360 livre)
    private float avataraYawRad = AVATARA_DEFAULT_YAW_RAD;
    private float avataraPitchRad = AVATARA_PITCH_RAD;
    private float avataraDistance = AVATARA_DEFAULT_DISTANCE;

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

    /**
     * Alterna imediatamente para um modo ja posicionando os angulos iniciais sem atraso (ideal no boot).
     */
    public void snapToMode(Mode newMode) {
        if (newMode == null) {
            return;
        }
        this.mode = newMode;
        this.yawRad = desiredYawFor(newMode);
        this.pitchRad = desiredPitchFor(newMode);
        this.distance = desiredDistanceFor(newMode);
        this.fovRad = desiredFovFor(newMode);
        updateViewMatrix();
        updateProjectionMatrix(aspectRatio);
    }

    public Mode toggleMode() {
        this.mode = (this.mode == Mode.FREE_ORBITAL) ? Mode.TOP_DOWN_ARCADE : Mode.FREE_ORBITAL;
        return this.mode;
    }

    /**
     * Cicla entre os 3 modos estilo Avatara: AVATARA_QUARTER -> FREE_ORBITAL -> TOP_DOWN_ARCADE.
     */
    public Mode cycleAvataraModes() {
        this.mode = switch (this.mode) {
            case AVATARA_QUARTER -> Mode.FREE_ORBITAL;
            case FREE_ORBITAL -> Mode.TOP_DOWN_ARCADE;
            case TOP_DOWN_ARCADE -> Mode.AVATARA_QUARTER;
        };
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
            this.topDownYawRad = clamp(this.topDownYawRad + deltaYawRad, TOP_DOWN_MIN_YAW_RAD, TOP_DOWN_MAX_YAW_RAD);
            this.topDownPitchRad = clamp(this.topDownPitchRad + deltaPitchRad, TOP_DOWN_MIN_PITCH_RAD, TOP_DOWN_MAX_PITCH_RAD);
            this.yawRad = this.topDownYawRad;
            this.pitchRad = this.topDownPitchRad;
            return;
        }
        if (mode == Mode.AVATARA_QUARTER) {
            this.avataraYawRad = normalizeAngle(this.avataraYawRad + deltaYawRad);
            this.avataraPitchRad = clamp(this.avataraPitchRad + deltaPitchRad, AVATARA_MIN_PITCH_RAD, AVATARA_MAX_PITCH_RAD);
            this.yawRad = this.avataraYawRad;
            this.pitchRad = this.avataraPitchRad;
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
        } else if (mode == Mode.AVATARA_QUARTER) {
            this.avataraDistance = clamp(this.avataraDistance + deltaDistance, AVATARA_MIN_DISTANCE, AVATARA_MAX_DISTANCE);
            this.distance = this.avataraDistance;
        } else {
            this.freeDistance = clamp(this.freeDistance + deltaDistance, MIN_DISTANCE, MAX_DISTANCE);
            this.distance = this.freeDistance;
        }
    }

    /**
     * Interpola suavemente angulo, distancia e FOV ao alternar entre modos de camera.
     */
    public void update(float deltaTime) {
        if (!Float.isFinite(deltaTime) || deltaTime <= 0.0f) {
            return;
        }
        float desiredYaw = desiredYawFor(mode);
        float desiredPitch = desiredPitchFor(mode);
        float desiredDistance = desiredDistanceFor(mode);
        float desiredFov = desiredFovFor(mode);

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

    private float desiredYawFor(Mode m) {
        return switch (m) {
            case TOP_DOWN_ARCADE -> topDownYawRad;
            case AVATARA_QUARTER -> avataraYawRad;
            case FREE_ORBITAL -> freeYawRad;
        };
    }

    private float desiredPitchFor(Mode m) {
        return switch (m) {
            case TOP_DOWN_ARCADE -> topDownPitchRad;
            case AVATARA_QUARTER -> avataraPitchRad;
            case FREE_ORBITAL -> freePitchRad;
        };
    }

    private float desiredDistanceFor(Mode m) {
        return switch (m) {
            case TOP_DOWN_ARCADE -> topDownDistance;
            case AVATARA_QUARTER -> avataraDistance;
            case FREE_ORBITAL -> freeDistance;
        };
    }

    private static float desiredFovFor(Mode m) {
        return switch (m) {
            case TOP_DOWN_ARCADE -> TOP_DOWN_FOV_RAD;
            case AVATARA_QUARTER -> AVATARA_FOV_RAD;
            case FREE_ORBITAL -> FREE_FOV_RAD;
        };
    }

    /**
     * Projeta um clique 2D da tela (mouseX, mouseY) no plano horizontal do chao (Y = groundY)
     * para Click-to-Move e selecao de alvo estilo AVATARA. Zero alocacoes no heap.
     */
    public boolean unprojectToGroundXZ(
            float mouseX,
            float mouseY,
            int screenWidth,
            int screenHeight,
            float groundY,
            float[] outXZ
    ) {
        if (screenWidth <= 0 || screenHeight <= 0 || outXZ == null || outXZ.length < 2) {
            return false;
        }
        float ndcX = (2.0f * mouseX / screenWidth) - 1.0f;
        float ndcY = 1.0f - (2.0f * mouseY / screenHeight);

        projectionMatrix.mul(viewMatrix, invViewProj).invert();
        rayNear.set(ndcX, ndcY, -1.0f, 1.0f).mul(invViewProj);
        rayFar.set(ndcX, ndcY, 1.0f, 1.0f).mul(invViewProj);
        if (Math.abs(rayNear.w) < 1e-6f || Math.abs(rayFar.w) < 1e-6f) {
            return false;
        }
        rayNear.div(rayNear.w);
        rayFar.div(rayFar.w);

        float dirX = rayFar.x - rayNear.x;
        float dirY = rayFar.y - rayNear.y;
        float dirZ = rayFar.z - rayNear.z;
        if (Math.abs(dirY) < 1e-5f) {
            return false;
        }
        float t = (groundY - rayNear.y) / dirY;
        if (!Float.isFinite(t) || t <= 0.0f) {
            return false;
        }
        float hitX = rayNear.x + dirX * t;
        float hitZ = rayNear.z + dirZ * t;
        if (!Float.isFinite(hitX) || !Float.isFinite(hitZ)) {
            return false;
        }
        outXZ[0] = Math.max(-40.0f, Math.min(40.0f, hitX));
        outXZ[1] = Math.max(-40.0f, Math.min(40.0f, hitZ));
        return true;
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