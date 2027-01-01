/*
 * This file is part of Cloth Config.
 * Copyright (C) 2020 - 2021 shedaniel
 * Modified for Minecraft 1.7.10 and GTNH on 2026-11-22.
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.Config;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.event.ConfigSerializeEvent;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.event.ConfigSerializeEvent.Result;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.serializer.ConfigSerializer;

@ApiStatus.Internal
public class ConfigManager<T extends ConfigData> implements ConfigHolder<T> {

    private final Logger logger;
    private final Config definition;
    private final Class<T> configClass;
    private final ConfigSerializer<T> serializer;

    private final List<ConfigSerializeEvent.Save<T>> saveEvent = new ArrayList<>();
    private final List<ConfigSerializeEvent.Load<T>> loadEvent = new ArrayList<>();

    private volatile T config;

    ConfigManager(Config definition, Class<T> configClass, ConfigSerializer<T> serializer) {
        logger = LogManager.getLogger();

        this.definition = definition;
        this.configClass = configClass;
        this.serializer = serializer;

        if (load()) {
            save();
        }
    }

    public Config getDefinition() {
        return definition;
    }

    @Override
    @NotNull
    public Class<T> getConfigClass() {
        return configClass;
    }

    public ConfigSerializer<T> getSerializer() {
        return serializer;
    }

    @Override
    public void save() {
        save(false);
    }

    /** Saves for an interactive caller, reporting write failures and listener cancellation. */
    public void saveOrThrow() {
        save(true);
    }

    private void save(boolean reportFailure) {
        for (ConfigSerializeEvent.Save<T> save : saveEvent) {
            Result result = save.onSave(this, config);
            if (result == Result.FAIL) {
                if (reportFailure) {
                    throw new IllegalStateException(
                        "Saving config was cancelled by a listener: " + configClass.getName());
                }
                return;
            } else if (result != Result.PASS) {
                break;
            }
        }
        try {
            serializer.serialize(config);
        } catch (ConfigSerializer.SerializationException e) {
            if (reportFailure) {
                throw new IllegalStateException("Failed to save config " + configClass.getName(), e);
            }
            logger.error("Failed to save config '{}'", configClass, e);
        }
    }

    @Override
    public boolean load() {
        try {
            T deserialized = serializer.deserialize();
            if (deserialized == null) {
                throw new ConfigSerializer.SerializationException(new IllegalArgumentException("Empty config"));
            }

            for (ConfigSerializeEvent.Load<T> load : loadEvent) {
                Result result = load.onLoad(this, deserialized);
                if (result == Result.FAIL) {
                    config = serializer.createDefault();
                    config.validatePostLoad();
                    return false;
                } else if (result != Result.PASS) {
                    break;
                }
            }

            config = deserialized;
            config.validatePostLoad();
            return true;
        } catch (ConfigSerializer.SerializationException | ConfigData.ValidationException e) {
            logger.error("Failed to load config '{}', using default!", configClass, e);
            resetToDefault();
            return false;
        }
    }

    @Override
    public T getConfig() {
        return config;
    }

    @Override
    public void registerLoadListener(ConfigSerializeEvent.Load<T> load) {
        this.loadEvent.add(load);
    }

    @Override
    public void resetToDefault() {
        config = serializer.createDefault();
        try {
            config.validatePostLoad();
        } catch (ConfigData.ValidationException v) {
            throw new RuntimeException("result of createDefault() was invalid!", v);
        }
    }

    @Override
    public void setConfig(T config) {
        this.config = config;
    }

    @Override
    public void registerSaveListener(ConfigSerializeEvent.Save<T> save) {
        this.saveEvent.add(save);
    }
}
