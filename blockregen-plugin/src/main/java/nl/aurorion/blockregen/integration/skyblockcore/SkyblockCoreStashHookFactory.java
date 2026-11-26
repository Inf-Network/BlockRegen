package nl.aurorion.blockregen.integration.skyblockcore;

import nl.aurorion.blockregen.BlockRegenPlugin;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.util.Objects;
import java.util.logging.Level;

/**
 * Loads {@link SkyblockCoreStashHook} reflectively so BlockRegen still starts without Skyblock-Core,
 * or with a Skyblock-Core whose API no longer matches.
 */
public final class SkyblockCoreStashHookFactory implements BlockRewardDeliveryGatewayFactory {

    private static final String SKYBLOCK_CORE = "Skyblock-Core";
    private static final String HOOK_CLASS = "nl.aurorion.blockregen.integration.skyblockcore.SkyblockCoreStashHook";

    private final BlockRegenPlugin plugin;

    public SkyblockCoreStashHookFactory(@NotNull BlockRegenPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    @Override
    public @Nullable BlockRewardDeliveryGateway create() {
        Plugin core = plugin.getServer().getPluginManager().getPlugin(SKYBLOCK_CORE);
        if (core == null || !core.isEnabled()) {
            return null;
        }
        try {
            Class<?> hookType = Class.forName(HOOK_CLASS, true, plugin.getClass().getClassLoader());
            Constructor<?> constructor = hookType.getConstructor(BlockRegenPlugin.class);
            return (BlockRewardDeliveryGateway) constructor.newInstance(plugin);
        } catch (Throwable failure) {
            plugin.getLogger().log(Level.WARNING, "Skyblock-Core Item Stash API is incompatible; the optional hook was disabled.", failure);
            return null;
        }
    }
}
