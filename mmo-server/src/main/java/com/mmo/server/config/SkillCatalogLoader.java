package com.mmo.server.config;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class SkillCatalogLoader {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Path DEFAULT_RELATIVE_PATH = Path.of("data", "skills.json");

    private SkillCatalogLoader() {
    }

    public static SkillCatalog loadDefault() throws IOException {
        Path direct = DEFAULT_RELATIVE_PATH.toAbsolutePath().normalize();
        if (Files.isRegularFile(direct)) {
            return load(direct);
        }
        Path parentFallback = Path.of("..").resolve(DEFAULT_RELATIVE_PATH).toAbsolutePath().normalize();
        if (Files.isRegularFile(parentFallback)) {
            return load(parentFallback);
        }
        throw new IOException("Catalogo de skills nao encontrado em " + direct + " nem em " + parentFallback);
    }

    public static SkillCatalog load(Path path) throws IOException {
        if (path == null) {
            throw new IllegalArgumentException("Caminho de skills nao pode ser nulo");
        }
        return MAPPER.readValue(Files.newBufferedReader(path), SkillCatalog.class);
    }
}
