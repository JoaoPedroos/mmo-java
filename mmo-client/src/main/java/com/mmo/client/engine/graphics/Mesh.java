package com.mmo.client.engine.graphics;

import static org.lwjgl.opengl.GL33.*;

public final class Mesh implements AutoCloseable {

    private final int vaoId;
    private final int posVboId;
    private final int colVboId;
    private final int normVboId;
    private final int vertexCount;
    private final int glDrawMode;

    public Mesh(MeshData data) {
        this.vertexCount = data.vertexCount();
        this.glDrawMode = (data.primitiveType() == MeshData.PrimitiveType.LINES) ? GL_LINES : GL_TRIANGLES;

        this.vaoId = glGenVertexArrays();
        glBindVertexArray(vaoId);

        this.posVboId = uploadAttribute(0, data.positions());
        this.colVboId = uploadAttribute(1, data.colors());
        this.normVboId = uploadAttribute(2, data.normals());

        glBindBuffer(GL_ARRAY_BUFFER, 0);
        glBindVertexArray(0);
    }

    public void render() {
        glBindVertexArray(vaoId);
        glDrawArrays(glDrawMode, 0, vertexCount);
        glBindVertexArray(0);
    }

    @Override
    public void close() {
        glDeleteBuffers(posVboId);
        glDeleteBuffers(colVboId);
        glDeleteBuffers(normVboId);
        glDeleteVertexArrays(vaoId);
    }

    private static int uploadAttribute(int location, float[] values) {
        int vboId = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vboId);
        glBufferData(GL_ARRAY_BUFFER, values, GL_STATIC_DRAW);
        glVertexAttribPointer(location, 3, GL_FLOAT, false, 0, 0L);
        glEnableVertexAttribArray(location);
        return vboId;
    }
}