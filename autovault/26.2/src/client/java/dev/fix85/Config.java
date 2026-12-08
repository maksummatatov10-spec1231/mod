package dev.fix85;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Настройки мода. Хранятся в {@code config/autovault.json}.
 *
 * <p>Устойчивость к повреждённому файлу: чтение в try/catch (битый JSON больше не роняет игру),
 * запись атомарная (temp + move), идентификаторы предметов нормализуются при загрузке.</p>
 */
public class Config {
    /** Пресеты, которые нельзя удалить кнопкой «очистить». */
    public static final Set<String> PRESETS = Set.of(
            "minecraft:trident",
            "minecraft:mace",
            "minecraft:heavy_core",
            "minecraft:enchanted_book");

    private static final Logger LOGGER = LoggerFactory.getLogger("autovault");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "autovault.json";
    private static final int SCHEMA = 2;

    public int configVersion = SCHEMA;

    public boolean enabled = true;
    public boolean useFilter = true;
    public Set<String> filter = new LinkedHashSet<>();
    public boolean requireWindBurstOnBook = true;
    public boolean openOminous = true;
    public boolean openNormal = true;

    private static Config instance;

    public static Config get() {
        Config current = instance;
        if (current == null) {
            current = defaults();
            instance = current;
        }
        return current;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    public static void load() {
        Path path = file();
        if (!Files.exists(path)) {
            instance = defaults();
            save();
            return;
        }
        try {
            String json = Files.readString(path);
            Config loaded = GSON.fromJson(json, Config.class);
            instance = loaded != null ? loaded : defaults();
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Auto Vault: could not read {}, falling back to defaults", path, e);
            backupBroken(path);
            instance = defaults();
        }
        Config config = get();
        config.sanitize();
        if (config.configVersion < SCHEMA) {
            config.configVersion = SCHEMA;
            save();
        }
    }

    public static void save() {
        Path path = file();
        Path tmp = path.resolveSibling(FILE_NAME + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(tmp, GSON.toJson(get()));
            try {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.warn("Auto Vault: could not save config to {}", path, e);
        }
    }

    public static void resetToDefaults() {
        instance = defaults();
        save();
    }

    /** Приводит список фильтра к каноническому виду: нижний регистр, без пустых и битых id. */
    private void sanitize() {
        Set<String> cleaned = new LinkedHashSet<>();
        if (filter != null) {
            for (String raw : filter) {
                if (raw == null) {
                    continue;
                }
                String id = raw.trim().toLowerCase(Locale.ROOT);
                if (id.isEmpty()) {
                    continue;
                }
                if (Identifier.tryParse(id) == null) {
                    LOGGER.warn("Auto Vault: ignoring invalid item id '{}' in config", raw);
                    continue;
                }
                cleaned.add(id);
            }
        }
        filter = cleaned;
    }

    private static void backupBroken(Path path) {
        try {
            Files.move(path, path.resolveSibling(FILE_NAME + ".broken"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
            LOGGER.debug("Auto Vault: could not move broken config aside", ignored);
        }
    }

    private static Config defaults() {
        Config config = new Config();
        config.filter.add("minecraft:trident");
        config.filter.add("minecraft:mace");
        config.filter.add("minecraft:heavy_core");
        config.filter.add("minecraft:enchanted_book");
        return config;
    }
}
