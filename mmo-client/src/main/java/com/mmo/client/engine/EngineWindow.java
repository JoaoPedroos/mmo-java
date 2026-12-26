package com.mmo.client.engine;

import com.mmo.client.engine.camera.OrbitalCamera;
import com.mmo.client.hud.HudModalManager;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33.*;
import static org.lwjgl.system.MemoryUtil.NULL;

public final class EngineWindow implements AutoCloseable {

    private static final float MOUSE_SENSITIVITY = 0.006f;
    private static final float ZOOM_SPEED = 1.2f;
    private static final int MAX_CHAT_INPUT_CHARS = 80;

    private final long handle;
    private final GLFWErrorCallback errorCallback;

    private int width;
    private int height;
    private boolean rightMousePressed;
    private double lastMouseX;
    private double lastMouseY;
    private double cursorX;
    private double cursorY;
    private boolean firstMouseSample = true;

    private boolean autoCombatTogglePending = false;
    private boolean escapePressedPending = false;
    private HudModalManager.ModalType modalTogglePending = null;

    private boolean leftClickPending = false;
    private float leftClickX;
    private float leftClickY;

    private boolean chatInputActive = false;
    private final StringBuilder chatBuffer = new StringBuilder(MAX_CHAT_INPUT_CHARS);
    private String pendingChatSubmit = null;

    public EngineWindow(int width, int height, String title, OrbitalCamera camera) {
        this.width = width;
        this.height = height;

        this.errorCallback = GLFWErrorCallback.createPrint(System.err);
        errorCallback.set();

        if (!glfwInit()) {
            throw new IllegalStateException("Falha ao inicializar GLFW.");
        }

        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
        glfwWindowHint(GLFW_SAMPLES, 4);

        this.handle = glfwCreateWindow(width, height, title, NULL, NULL);
        if (handle == NULL) {
            glfwTerminate();
            throw new IllegalStateException("Falha ao criar janela OpenGL 3.3.");
        }

        setupCallbacks(camera);

        glfwMakeContextCurrent(handle);
        glfwSwapInterval(1); // V-Sync ligado
        GL.createCapabilities();

        glEnable(GL_DEPTH_TEST);
        glEnable(GL_MULTISAMPLE);
        // Ceu azul-crepuscular limpo estilo fantasia estilizada (Avatara/Arcade)
        glClearColor(0.46f, 0.67f, 0.87f, 1.0f);
        glViewport(0, 0, width, height);
        camera.updateProjectionMatrix((float) width / Math.max(1, height));

        glfwShowWindow(handle);
    }

    public void setTitle(String title) {
        if (title != null) {
            glfwSetWindowTitle(handle, title);
        }
    }

    public void requestClose() {
        glfwSetWindowShouldClose(handle, true);
    }

    public boolean consumeAutoCombatToggle() {
        if (autoCombatTogglePending) {
            autoCombatTogglePending = false;
            return true;
        }
        return false;
    }

    public boolean consumeEscapePressed() {
        if (escapePressedPending) {
            escapePressedPending = false;
            return true;
        }
        return false;
    }

    public HudModalManager.ModalType consumeModalToggle() {
        HudModalManager.ModalType pending = modalTogglePending;
        modalTogglePending = null;
        return pending;
    }

    public boolean consumeLeftClick(float[] outXY) {
        if (!leftClickPending) {
            return false;
        }
        leftClickPending = false;
        outXY[0] = leftClickX;
        outXY[1] = leftClickY;
        return true;
    }

    public float mouseX() {
        return (float) cursorX;
    }

    public float mouseY() {
        return (float) cursorY;
    }

    public boolean isChatInputActive() {
        return chatInputActive;
    }

    public String chatInputText() {
        return chatBuffer.toString();
    }

    public String consumeSubmittedChat() {
        String submitted = pendingChatSubmit;
        pendingChatSubmit = null;
        return submitted;
    }

    private void setupCallbacks(OrbitalCamera camera) {
        glfwSetFramebufferSizeCallback(handle, (win, w, h) -> {
            if (w > 0 && h > 0) {
                this.width = w;
                this.height = h;
                glViewport(0, 0, w, h);
                camera.updateProjectionMatrix((float) w / h);
            }
        });

        glfwSetCharCallback(handle, (win, codepoint) -> {
            if (!chatInputActive || chatBuffer.length() >= MAX_CHAT_INPUT_CHARS) {
                return;
            }
            if (codepoint >= 32 && codepoint <= 255) {
                chatBuffer.append((char) codepoint);
            }
        });

        glfwSetKeyCallback(handle, (win, key, scancode, action, mods) -> {
            if (chatInputActive) {
                if (key == GLFW_KEY_ESCAPE && action == GLFW_PRESS) {
                    chatInputActive = false;
                    chatBuffer.setLength(0);
                } else if ((key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) && action == GLFW_PRESS) {
                    String text = chatBuffer.toString().trim();
                    if (!text.isEmpty()) {
                        pendingChatSubmit = text;
                    }
                    chatInputActive = false;
                    chatBuffer.setLength(0);
                } else if (key == GLFW_KEY_BACKSPACE && (action == GLFW_PRESS || action == GLFW_REPEAT)) {
                    if (!chatBuffer.isEmpty()) {
                        chatBuffer.deleteCharAt(chatBuffer.length() - 1);
                    }
                }
                return;
            }

            if (action != GLFW_PRESS) {
                return;
            }

            if (key == GLFW_KEY_ESCAPE) {
                escapePressedPending = true;
            } else if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) {
                chatInputActive = true;
                chatBuffer.setLength(0);
            } else if (key == GLFW_KEY_V) {
                OrbitalCamera.Mode activeMode = camera.cycleAvataraModes();
                System.out.println("[mmo-client] Camera alternada para: " + activeMode);
            } else if (key == GLFW_KEY_B) {
                autoCombatTogglePending = true;
            } else if (key == GLFW_KEY_C) {
                modalTogglePending = HudModalManager.ModalType.CLASSES;
            } else if (key == GLFW_KEY_I) {
                modalTogglePending = HudModalManager.ModalType.FORGE;
            } else if (key == GLFW_KEY_M) {
                modalTogglePending = HudModalManager.ModalType.MARKET;
            }
        });

        glfwSetMouseButtonCallback(handle, (win, button, action, mods) -> {
            if (button == GLFW_MOUSE_BUTTON_RIGHT) {
                rightMousePressed = (action == GLFW_PRESS);
                firstMouseSample = true;
            } else if (button == GLFW_MOUSE_BUTTON_LEFT && action == GLFW_PRESS) {
                leftClickPending = true;
                leftClickX = (float) cursorX;
                leftClickY = (float) cursorY;
            }
        });

        glfwSetCursorPosCallback(handle, (win, xpos, ypos) -> {
            this.cursorX = xpos;
            this.cursorY = ypos;
            if (!rightMousePressed) {
                return;
            }
            if (firstMouseSample) {
                lastMouseX = xpos;
                lastMouseY = ypos;
                firstMouseSample = false;
                return;
            }
            double dx = xpos - lastMouseX;
            double dy = ypos - lastMouseY;
            lastMouseX = xpos;
            lastMouseY = ypos;

            camera.rotate((float) (-dx * MOUSE_SENSITIVITY), (float) (dy * MOUSE_SENSITIVITY));
        });

        glfwSetScrollCallback(handle, (win, xOffset, yOffset) ->
                camera.zoom((float) (-yOffset * ZOOM_SPEED))
        );
    }

    public boolean shouldClose() {
        return glfwWindowShouldClose(handle);
    }

    public boolean isKeyPressed(int glfwKey) {
        if (chatInputActive) {
            return false;
        }
        return glfwGetKey(handle, glfwKey) == GLFW_PRESS;
    }

    public void beginFrame() {
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
    }

    public void endFrame() {
        glfwSwapBuffers(handle);
        glfwPollEvents();
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    @Override
    public void close() {
        glfwDestroyWindow(handle);
        glfwTerminate();
        errorCallback.free();
    }
}