package com.mmo.client.engine.graphics;

import java.util.ArrayList;
import java.util.List;

/**
 * Cena 3D multi-malha / multi-material carregada de um arquivo .glb (ex: mapa medieval do Blender).
 * Renderiza todas as partes com o shader texturizado e libera toda memoria de GPU em {@link #close()}.
 */
public final class GlbScene implements AutoCloseable {

    private final List<TexturedMesh> parts;

    public GlbScene(List<GlbModelData> partsData) {
        this.parts = new ArrayList<>(partsData.size());
        for (int i = 0; i < partsData.size(); i++) {
            this.parts.add(new TexturedMesh(partsData.get(i)));
        }
    }

    public int partCount() {
        return parts.size();
    }

    public void render() {
        for (int i = 0; i < parts.size(); i++) {
            parts.get(i).render();
        }
    }

    @Override
    public void close() {
        for (int i = 0; i < parts.size(); i++) {
            parts.get(i).close();
        }
    }
}
