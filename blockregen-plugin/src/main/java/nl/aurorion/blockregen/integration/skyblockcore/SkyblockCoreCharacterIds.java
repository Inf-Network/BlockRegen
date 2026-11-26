package nl.aurorion.blockregen.integration.skyblockcore;

import nl.aurorion.blockregen.BlockRegenPlugin;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Asks Skyblock-Core for the active character when it is enabled, otherwise uses the account id
 * (single-profile behaviour). Never touches Skyblock-Core classes unless the plugin is enabled.
 */
final class SkyblockCoreCharacterIds implements CharacterIdResolver {

    private static final String SKYBLOCK_CORE = "Skyblock-Core";

    private final BlockRegenPlugin plugin;
    private volatile boolean warned;

    SkyblockCoreCharacterIds(@NotNull BlockRegenPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    @Override
    public @NotNull UUID characterId(@NotNull Player player) {
        Plugin core = plugin.getServer().getPluginManager().getPlugin(SKYBLOCK_CORE);
        if (core == null || !core.isEnabled()) {
            return player.getUniqueId();
        }
        try {
            return SkyblockCoreProfileLookup.characterId(player);
        } catch (LinkageError | RuntimeException failure) {
            if (!warned) {
                warned = true;
                plugin.getLogger().log(Level.WARNING,
                        "Skyblock-Core profile API is unavailable; BlockRegen rewards use account ids.", failure);
            }
            return player.getUniqueId();
        }
    }
}
