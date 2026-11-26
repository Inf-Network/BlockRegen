package nl.aurorion.blockregen.integration.skyblockcore;

import nl.aurorion.blockregen.BlockRegenPlugin;
import org.bukkit.configuration.file.FileConfiguration;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * {@code integrations.skyblock-core-item-stash} in Settings.yml.
 */
public final class SkyblockCoreStashSettings {

    static final String ROOT = "integrations.skyblock-core-item-stash";
    static final String DEFAULT_FALLBACK = "ORIGINAL_DELIVERY";
    static final String DEFAULT_STASHED_MESSAGE = "&e背包已满，&f%amount% &e个采集奖励已进入暂存。";
    static final String DEFAULT_FALLBACK_MESSAGE = "&c暂存当前不可用，奖励已按原方式掉落。";

    private final boolean enabled;
    private final boolean notifyStashed;
    private final String stashedMessage;
    private final String fallbackMessage;

    private SkyblockCoreStashSettings(boolean enabled, boolean notifyStashed,
                                      @NotNull String stashedMessage, @NotNull String fallbackMessage) {
        this.enabled = enabled;
        this.notifyStashed = notifyStashed;
        this.stashedMessage = stashedMessage;
        this.fallbackMessage = fallbackMessage;
    }

    /**
     * Reads the section, writing missing defaults back to Settings.yml.
     */
    @NotNull
    public static SkyblockCoreStashSettings load(@NotNull BlockRegenPlugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        FileConfiguration config = plugin.getConfig();
        boolean changed = false;
        changed |= setDefault(config, ROOT + ".enabled", true);
        changed |= setDefault(config, ROOT + ".fallback", DEFAULT_FALLBACK);
        changed |= setDefault(config, ROOT + ".notify-stashed", true);
        changed |= setDefault(config, ROOT + ".messages.stashed", DEFAULT_STASHED_MESSAGE);
        changed |= setDefault(config, ROOT + ".messages.fallback", DEFAULT_FALLBACK_MESSAGE);
        if (changed) {
            plugin.getFiles().getSettings().save();
        }
        String fallback = config.getString(ROOT + ".fallback", DEFAULT_FALLBACK);
        if (!DEFAULT_FALLBACK.equalsIgnoreCase(fallback)) {
            plugin.getLogger().warning("Unsupported Skyblock-Core stash fallback '" + fallback + "'; using " + DEFAULT_FALLBACK + ".");
        }
        return from(config);
    }

    @NotNull
    public static SkyblockCoreStashSettings from(@NotNull FileConfiguration config) {
        Objects.requireNonNull(config, "config");
        return new SkyblockCoreStashSettings(
                config.getBoolean(ROOT + ".enabled", true),
                config.getBoolean(ROOT + ".notify-stashed", true),
                config.getString(ROOT + ".messages.stashed", DEFAULT_STASHED_MESSAGE),
                config.getString(ROOT + ".messages.fallback", DEFAULT_FALLBACK_MESSAGE));
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isNotifyStashed() {
        return notifyStashed;
    }

    @NotNull
    public String getStashedMessage() {
        return stashedMessage;
    }

    @NotNull
    public String getFallbackMessage() {
        return fallbackMessage;
    }

    private static boolean setDefault(FileConfiguration config, String path, Object value) {
        if (config.isSet(path)) {
            return false;
        }
        config.set(path, value);
        return true;
    }
}
