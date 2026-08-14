package nl.aurorion.blockregen.regeneration.struct;

import com.cryptomorin.xseries.XMaterial;
import lombok.Getter;
import nl.aurorion.blockregen.BlockRegenPlugin;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

/**
 * Persistable reset timer for an exhausted block in a Hypixel-style depletion chain.
 */
public class DepletionReset {

    @Getter
    private SimpleLocation location;

    @Getter
    private XMaterial exhaustedMaterial;

    @Getter
    private XMaterial resetMaterial;

    @Getter
    private long timeLeft;

    private transient Block block;
    private transient long resetTime;
    private transient BukkitTask task;

    public DepletionReset(@NotNull Block block,
                          @NotNull XMaterial exhaustedMaterial,
                          @NotNull XMaterial resetMaterial,
                          long timeLeft) {
        this.location = new SimpleLocation(block);
        this.block = block;
        this.exhaustedMaterial = exhaustedMaterial;
        this.resetMaterial = resetMaterial;
        this.timeLeft = Math.max(0L, timeLeft);
    }

    /** Used by Gson. */
    @SuppressWarnings("unused")
    private DepletionReset() {
    }

    /**
     * Start or resume the reset timer.
     *
     * @param resume when true, only a stored exhausted/reset block may be reclaimed
     * @return true when a timer was scheduled
     */
    public boolean start(@NotNull BlockRegenPlugin plugin,
                         @NotNull Runnable onComplete,
                         boolean resume) {
        stop();

        if (block == null && !convertLocation()) {
            return false;
        }

        XMaterial current = plugin.getBlockType(block);
        if (resume && current != exhaustedMaterial && current != resetMaterial) {
            return false;
        }

        if (timeLeft <= 0L) {
            restoreBlock(plugin);
            onComplete.run();
            return false;
        }

        plugin.getVersionManager().getMethods().setType(block, exhaustedMaterial);
        this.resetTime = System.currentTimeMillis() + timeLeft;
        long ticks = Math.max(1L, (timeLeft + 49L) / 50L);
        this.task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            restoreBlock(plugin);
            this.task = null;
            onComplete.run();
        }, ticks);
        return true;
    }

    public boolean convertLocation() {
        if (location == null) {
            return false;
        }

        this.block = location.toBlock();
        return this.block != null;
    }

    public void refreshTimeLeft() {
        if (resetTime > 0L) {
            this.timeLeft = Math.max(0L, resetTime - System.currentTimeMillis());
        }
    }

    /** Restore the visible block for a clean shutdown while retaining the pending timer for persistence. */
    public void prepareForShutdown(@NotNull BlockRegenPlugin plugin) {
        refreshTimeLeft();
        stop();
        restoreBlock(plugin);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void restoreBlock(@NotNull BlockRegenPlugin plugin) {
        if (block != null && plugin.getBlockType(block) == exhaustedMaterial) {
            plugin.getVersionManager().getMethods().setType(block, resetMaterial);
        }
    }
}
