package nl.aurorion.blockregen.integration.skyblockcore;

import lombok.extern.java.Log;
import nl.aurorion.blockregen.BlockRegenPlugin;
import nl.aurorion.blockregen.Message;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * BlockRegen's stock reward path: give to the inventory (or drop naturally), drop the overflow.
 */
@Log
public final class OriginalBlockRewardFallback implements BlockRewardFallback {

    private final BlockRegenPlugin plugin;
    private final CharacterIdResolver characterIds;

    OriginalBlockRewardFallback(@NotNull BlockRegenPlugin plugin, @NotNull CharacterIdResolver characterIds) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.characterIds = Objects.requireNonNull(characterIds, "characterIds");
    }

    @Override
    public @NotNull Result deliver(@NotNull BlockRewardDeliveryRequest request, @NotNull Mode mode) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(mode, "mode");
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("Block reward fallback must run on the Bukkit primary thread");
        }

        World blockWorld = resolveWorld(request.getBlockDropLocation());
        if (blockWorld == null) {
            return Result.DEFERRED_WORLD_UNAVAILABLE;
        }

        Location blockDrop = request.getBlockDropLocation().in(blockWorld);
        BlockState state = resolveBlockState(request, blockWorld, blockDrop);
        Player player = resolvePlayer(request, mode);
        List<Item> droppedEntities = new ArrayList<>();

        for (BlockRewardItem reward : request.getRewards()) {
            ItemStack item = reward.getItemStack();
            if (shouldDropAtBlock(reward.isDropNaturally(), player)) {
                log.fine(() -> "Dropping fallback item " + item.getType() + "x" + item.getAmount());
                droppedEntities.add(plugin.getVersionManager().getMethods().createDroppedItem(blockDrop, item));
                continue;
            }

            log.fine(() -> "Giving fallback item " + item.getType() + "x" + item.getAmount());
            Map<Integer, ItemStack> leftovers = player.getInventory().addItem(item);
            if (leftovers.isEmpty()) {
                continue;
            }
            boolean dropOverflow = mode == Mode.GUARANTEE_COMPLETE
                    || plugin.getConfig().getBoolean("Drop-Items-When-Full", true);
            if (!dropOverflow) {
                Message.INVENTORY_FULL_LOST.send(player);
                continue;
            }
            Message.INVENTORY_FULL_DROPPED.send(player);
            Location overflow = overflowLocation(request, player, blockDrop, mode);
            for (ItemStack leftover : leftovers.values()) {
                droppedEntities.add(plugin.getVersionManager().getMethods().createDroppedItem(overflow, leftover));
            }
        }

        if (player != null) {
            plugin.getVersionManager().getMethods().handleDropItemEvent(player, state, droppedEntities);
        }
        return Result.DELIVERED;
    }

    static boolean shouldDropAtBlock(boolean dropNaturally, @Nullable Player player) {
        return dropNaturally || player == null || !player.isOnline();
    }

    /**
     * The player whose inventory may receive the batch, or {@code null} to drop it at the block. A recovered
     * batch only goes to the inventory while the player is on the character that earned it.
     */
    @Nullable
    private Player resolvePlayer(BlockRewardDeliveryRequest request, Mode mode) {
        Player original = request.getOriginalPlayer();
        if (mode == Mode.ORIGINAL_DELIVERY && original != null) {
            return original;
        }
        Player current = Bukkit.getPlayer(request.getPlayerId());
        if (current == null || !current.isOnline()) {
            return null;
        }
        return request.getCharacterId().equals(characterIds.characterId(current)) ? current : null;
    }

    @NotNull
    private BlockState resolveBlockState(BlockRewardDeliveryRequest request, World world, Location location) {
        BlockState original = request.getOriginalBlockState();
        if (original != null && original.getWorld().equals(world)) {
            return original;
        }
        return world.getBlockAt(location.getBlockX(), location.getBlockY(), location.getBlockZ()).getState();
    }

    @NotNull
    private Location overflowLocation(BlockRewardDeliveryRequest request, Player player, Location blockDrop, Mode mode) {
        if (mode == Mode.ORIGINAL_DELIVERY) {
            return player.getLocation();
        }
        World overflowWorld = resolveWorld(request.getOverflowDropLocation());
        return overflowWorld == null ? blockDrop : request.getOverflowDropLocation().in(overflowWorld);
    }

    @Nullable
    private World resolveWorld(RewardLocation location) {
        World world = location.getWorldId() == null ? null : Bukkit.getWorld(location.getWorldId());
        return world == null ? Bukkit.getWorld(location.getWorldName()) : world;
    }
}
