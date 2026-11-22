// SPDX-License-Identifier: MIT
package com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.serializer;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.ConfigData;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.Config;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.util.Utils;

abstract class FileConfigSerializer<T extends ConfigData> implements ConfigSerializer<T> {

    protected final Class<T> configClass;
    private final Config definition;
    private final String extension;

    FileConfigSerializer(Config definition, Class<T> configClass, String extension) {
        this.definition = definition;
        this.configClass = configClass;
        this.extension = extension;
    }

    @Override
    public final void serialize(T config) throws SerializationException {
        Path destination = getPath();
        try {
            Files.createDirectories(destination.getParent());
            Path temporary = Files.createTempFile(destination.getParent(), "cloth-config-", ".tmp");
            try {
                write(config, temporary);
                try {
                    Files.move(
                        temporary,
                        destination,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException | RuntimeException e) {
            throw new SerializationException(e);
        }
    }

    @Override
    public final T deserialize() throws SerializationException {
        Path path = getPath();
        if (Files.notExists(path)) {
            return createDefault();
        }
        try {
            T config = read(path);
            if (config == null) {
                throw new IOException("Empty configuration: " + path);
            }
            return config;
        } catch (Exception e) {
            throw new SerializationException(e);
        }
    }

    private Path getPath() {
        return Utils.getConfigFolder()
            .resolve(definition.name() + extension);
    }

    protected abstract void write(T config, Path path) throws IOException;

    protected abstract T read(Path path) throws Exception;

    @Override
    public T createDefault() {
        return Utils.constructUnsafely(configClass);
    }
}
