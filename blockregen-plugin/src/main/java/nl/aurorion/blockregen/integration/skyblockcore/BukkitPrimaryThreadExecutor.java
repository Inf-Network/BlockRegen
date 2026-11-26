package nl.aurorion.blockregen.integration.skyblockcore;

import nl.aurorion.blockregen.BlockRegenPlugin;
import org.bukkit.Bukkit;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.concurrent.RejectedExecutionException;

final class BukkitPrimaryThreadExecutor implements PrimaryThreadExecutor {

    private final BlockRegenPlugin plugin;

    BukkitPrimaryThreadExecutor(@NotNull BlockRegenPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    @Override
    public boolean isPrimaryThread() {
        return Bukkit.isPrimaryThread();
    }

    @Override
    public void execute(@NotNull Runnable action) {
        Objects.requireNonNull(action, "action");
        if (isPrimaryThread()) {
            action.run();
        } else if (!plugin.isEnabled()) {
            throw new RejectedExecutionException("BlockRegen is disabled");
        } else {
            Bukkit.getScheduler().runTask(plugin, action);
        }
    }
}
