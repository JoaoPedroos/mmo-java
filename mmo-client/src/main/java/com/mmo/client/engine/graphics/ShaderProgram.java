package com.mmo.client.engine.graphics;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL33.*;

public final class ShaderProgram implements AutoCloseable {

    private final int programId;
    private final Map<String, Integer> uniformLocations = new HashMap<>();

    public ShaderProgram(String vertexSource, String fragmentSource) {
        int vertexId = compileShader(vertexSource, GL_VERTEX_SHADER);
        int fragmentId = compileShader(fragmentSource, GL_FRAGMENT_SHADER);

        this.programId = glCreateProgram();
        glAttachShader(programId, vertexId);
        glAttachShader(programId, fragmentId);
        glLinkProgram(programId);

        if (glGetProgrami(programId, GL_LINK_STATUS) == GL_FALSE) {
            String log = glGetProgramInfoLog(programId);
            glDeleteShader(vertexId);
            glDeleteShader(fragmentId);
            glDeleteProgram(programId);
            throw new IllegalStateException("Erro ao linkar shader program: " + log);
        }

        glDetachShader(programId, vertexId);
        glDetachShader(programId, fragmentId);
        glDeleteShader(vertexId);
        glDeleteShader(fragmentId);
    }

    public static ShaderProgram createBasicColorShader() {
        String vertex = """
                #version 330 core
                layout (location = 0) in vec3 aPos;
                layout (location = 1) in vec3 aColor;

                uniform mat4 uModel;
                uniform mat4 uView;
                uniform mat4 uProjection;

                out vec3 vColor;

                void main() {
                    vColor = aColor;
                    gl_Position = uProjection * uView * uModel * vec4(aPos, 1.0);
                }
                """;

        String fragment = """
                #version 330 core
                in vec3 vColor;
                out vec4 FragColor;

                void main() {
                    FragColor = vec4(vColor, 1.0);
                }
                """;

        return new ShaderProgram(vertex, fragment);
    }

    /**
     * Shader estilizado Cel-Shading (Toon) com bandas de luz, rim-light sutil
     * e neblina de horizonte para estetica 3D leve estilo Avatara / Arcade.
     */
    public static ShaderProgram createStylizedToonShader() {
        String vertex = """
                #version 330 core
                layout (location = 0) in vec3 aPos;
                layout (location = 1) in vec3 aColor;
                layout (location = 2) in vec3 aNormal;

                uniform mat4 uModel;
                uniform mat4 uView;
                uniform mat4 uProjection;

                out vec3 vColor;
                out vec3 vWorldNormal;
                out vec3 vWorldPos;

                void main() {
                    vec4 worldPos = uModel * vec4(aPos, 1.0);
                    vWorldPos = worldPos.xyz;
                    vWorldNormal = normalize(mat3(uModel) * aNormal);
                    vColor = aColor;
                    gl_Position = uProjection * uView * worldPos;
                }
                """;

        String fragment = """
                #version 330 core
                in vec3 vColor;
                in vec3 vWorldNormal;
                in vec3 vWorldPos;

                uniform vec3 uLightDir;
                uniform vec3 uCameraPos;
                uniform vec3 uFogColor;
                uniform int uUnlit;

                out vec4 FragColor;

                void main() {
                    vec3 finalColor;
                    if (uUnlit != 0) {
                        finalColor = vColor;
                    } else {
                        vec3 n = normalize(vWorldNormal);
                        vec3 l = normalize(uLightDir);
                        float ndotl = dot(n, l);

                        // Iluminacao em 3 bandas toon nitidas (estilo arcade/Avatara)
                        float toonBand;
                        if (ndotl > 0.55) {
                            toonBand = 1.08;
                        } else if (ndotl > 0.12) {
                            toonBand = 0.88;
                        } else {
                            toonBand = 0.64;
                        }

                        // Luz de contorno sutil (rim light) para destacar silhuetas 3D
                        vec3 viewDir = normalize(uCameraPos - vWorldPos);
                        float rim = 1.0 - max(dot(n, viewDir), 0.0);
                        float rimFactor = smoothstep(0.68, 0.95, rim) * 0.14;

                        // Leve tom frio nas sombras para contraste de fantasia
                        vec3 shadowTint = mix(vec3(0.86, 0.91, 1.0), vec3(1.0), step(0.12, ndotl));
                        finalColor = vColor * toonBand * shadowTint + vec3(rimFactor);
                    }

                    // Neblina suave apenas longe no horizonte
                    float dist = length(uCameraPos - vWorldPos);
                    float fogFactor = clamp((dist - 55.0) / 85.0, 0.0, 0.72);
                    finalColor = mix(finalColor, uFogColor, fogFactor);

                    FragColor = vec4(clamp(finalColor, 0.0, 1.0), 1.0);
                }
                """;

        return new ShaderProgram(vertex, fragment);
    }

    /**
     * Shader 2D ortografico com suporte a alpha blending para a HUD na tela.
     */
    public static ShaderProgram createHud2DShader() {
        String vertex = """
                #version 330 core
                layout (location = 0) in vec2 aPos;
                layout (location = 1) in vec4 aColor;

                uniform mat4 uProjection;
                out vec4 vColor;

                void main() {
                    vColor = aColor;
                    gl_Position = uProjection * vec4(aPos, 0.0, 1.0);
                }
                """;

        String fragment = """
                #version 330 core
                in vec4 vColor;
                out vec4 FragColor;

                void main() {
                    FragColor = vColor;
                }
                """;

        return new ShaderProgram(vertex, fragment);
    }

    /**
     * Shader estilizado com textura albedo 2D (modelos .glb) integrado a luz e neblina do mundo.
     */
    public static ShaderProgram createTexturedToonShader() {
        String vertex = """
                #version 330 core
                layout (location = 0) in vec3 aPos;
                layout (location = 1) in vec3 aNormal;
                layout (location = 2) in vec2 aTexCoord;

                uniform mat4 uModel;
                uniform mat4 uView;
                uniform mat4 uProjection;

                out vec3 vWorldNormal;
                out vec3 vWorldPos;
                out vec2 vTexCoord;

                void main() {
                    vec4 worldPos = uModel * vec4(aPos, 1.0);
                    vWorldPos = worldPos.xyz;
                    vWorldNormal = normalize(mat3(uModel) * aNormal);
                    vTexCoord = aTexCoord;
                    gl_Position = uProjection * uView * worldPos;
                }
                """;

        String fragment = """
                #version 330 core
                in vec3 vWorldNormal;
                in vec3 vWorldPos;
                in vec2 vTexCoord;

                uniform sampler2D uAlbedoTex;
                uniform vec3 uLightDir;
                uniform vec3 uCameraPos;
                uniform vec3 uFogColor;

                out vec4 FragColor;

                void main() {
                    vec3 albedo = texture(uAlbedoTex, vTexCoord).rgb;
                    vec3 n = normalize(vWorldNormal);
                    vec3 l = normalize(uLightDir);
                    float ndotl = dot(n, l);

                    // Iluminacao Golden-Hour estilizada estilo AVATARA para destacar texturas e armaduras .glb
                    float sunBlend = smoothstep(-0.22, 0.82, ndotl);
                    float lit = mix(0.60, 1.16, sunBlend);

                    vec3 viewDir = normalize(uCameraPos - vWorldPos);
                    float rim = 1.0 - max(dot(n, viewDir), 0.0);
                    float rimFactor = smoothstep(0.64, 0.96, rim) * 0.16;
                    vec3 rimTint = vec3(1.00, 0.91, 0.72) * rimFactor;

                    vec3 lightTint = mix(vec3(0.86, 0.91, 1.03), vec3(1.04, 1.01, 0.95), smoothstep(-0.05, 0.35, ndotl));
                    vec3 finalColor = albedo * lit * lightTint + rimTint;

                    float dist = length(uCameraPos - vWorldPos);
                    float fogFactor = clamp((dist - 58.0) / 88.0, 0.0, 0.70);
                    finalColor = mix(finalColor, uFogColor, fogFactor);

                    FragColor = vec4(clamp(finalColor, 0.0, 1.0), 1.0);
                }
                """;

        return new ShaderProgram(vertex, fragment);
    }

    public void bind() {
        glUseProgram(programId);
    }

    public void unbind() {
        glUseProgram(0);
    }

    public void setUniformMatrix4f(String name, Matrix4f matrix) {
        int location = getUniformLocation(name);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer buffer = stack.mallocFloat(16);
            matrix.get(buffer);
            glUniformMatrix4fv(location, false, buffer);
        }
    }

    public void setUniform3f(String name, float x, float y, float z) {
        glUniform3f(getUniformLocation(name), x, y, z);
    }

    public void setUniform3f(String name, Vector3f vec) {
        glUniform3f(getUniformLocation(name), vec.x, vec.y, vec.z);
    }

    public void setUniform1i(String name, int value) {
        glUniform1i(getUniformLocation(name), value);
    }

    private int getUniformLocation(String name) {
        return uniformLocations.computeIfAbsent(name, n -> {
            int loc = glGetUniformLocation(programId, n);
            if (loc < 0) {
                throw new IllegalArgumentException("Uniform nao encontrado no shader: " + n);
            }
            return loc;
        });
    }

    @Override
    public void close() {
        glDeleteProgram(programId);
    }

    private static int compileShader(String source, int type) {
        int shaderId = glCreateShader(type);
        glShaderSource(shaderId, source);
        glCompileShader(shaderId);

        if (glGetShaderi(shaderId, GL_COMPILE_STATUS) == GL_FALSE) {
            String log = glGetShaderInfoLog(shaderId);
            glDeleteShader(shaderId);
            throw new IllegalStateException("Erro ao compilar shader (" + type + "): " + log);
        }
        return shaderId;
    }
}