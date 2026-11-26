package nl.aurorion.blockregen.integration.skyblockcore;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One final reward batch of a block break, captured on the primary thread.
 *
 * <p>{@code playerId} is the Minecraft account (used to find the online player); {@code characterId} is
 * the Skyblock-Core profile that earned the rewards and receives the delivery. Without Skyblock-Core they
 * are equal.
 */
public final class BlockRewardDeliveryRequest {

    private final RewardOperationId operationId;
    private final UUID playerId;
    private final UUID characterId;
    private final RewardLocation blockDropLocation;
    private final RewardLocation overflowDropLocation;
    private final List<BlockRewardItem> rewards;
    private final long requestedAmount;
    // Only present for batches captured in this session; restored batches resolve them again.
    private final BlockState originalBlockState;
    private final Player originalPlayer;

    private BlockRewardDeliveryRequest(@NotNull RewardOperationId operationId,
                                       @NotNull UUID playerId,
                                       @NotNull UUID characterId,
                                       @NotNull RewardLocation blockDropLocation,
                                       @NotNull RewardLocation overflowDropLocation,
                                       @NotNull List<BlockRewardItem> rewards,
                                       @Nullable BlockState originalBlockState,
                                       @Nullable Player originalPlayer) {
        this.operationId = Objects.requireNonNull(operationId, "operationId");
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.characterId = Objects.requireNonNull(characterId, "characterId");
        this.blockDropLocation = Objects.requireNonNull(blockDropLocation, "blockDropLocation");
        this.overflowDropLocation = Objects.requireNonNull(overflowDropLocation, "overflowDropLocation");
        this.rewards = copyRewards(rewards);
        if (this.rewards.isEmpty()) {
            throw new IllegalArgumentException("A reward operation must contain at least one item");
        }
        long total = 0L;
        for (BlockRewardItem reward : this.rewards) {
            total = Math.addExact(total, (long) reward.getItemStack().getAmount());
        }
        this.requestedAmount = total;
        this.originalBlockState = originalBlockState;
        this.originalPlayer = originalPlayer;
    }

    /**
     * @return the batch, or {@code null} when no non-empty item remains.
     */
    @Nullable
    public static BlockRewardDeliveryRequest capture(@NotNull RewardOperationId operationId,
                                                     @NotNull Map<ItemStack, Boolean> finalRewards,
                                                     @NotNull BlockState blockState,
                                                     @NotNull Player player,
                                                     @NotNull UUID characterId) {
        Objects.requireNonNull(finalRewards, "finalRewards");
        List<BlockRewardItem> rewards = new ArrayList<>();
        for (Map.Entry<ItemStack, Boolean> entry : finalRewards.entrySet()) {
            ItemStack item = entry.getKey();
            if (item != null && item.getType() != Material.AIR && item.getAmount() > 0) {
                rewards.add(new BlockRewardItem(item, Boolean.TRUE.equals(entry.getValue())));
            }
        }
        if (rewards.isEmpty()) {
            return null;
        }
        Location blockDrop = blockState.getLocation().clone().add(0.5, 0.5, 0.5);
        return new BlockRewardDeliveryRequest(operationId, player.getUniqueId(), characterId,
                RewardLocation.capture(blockDrop), RewardLocation.capture(player.getLocation()),
                rewards, blockState, player);
    }

    @NotNull
    public static BlockRewardDeliveryRequest restore(@NotNull RewardOperationId operationId,
                                                     @NotNull UUID playerId,
                                                     @NotNull UUID characterId,
                                                     @NotNull RewardLocation blockDropLocation,
                                                     @NotNull RewardLocation overflowDropLocation,
                                                     @NotNull List<BlockRewardItem> rewards) {
        return new BlockRewardDeliveryRequest(operationId, playerId, characterId, blockDropLocation,
                overflowDropLocation, rewards, null, null);
    }

    @NotNull
    public RewardOperationId getOperationId() {
        return operationId;
    }

    @NotNull
    public String getOperationKey() {
        return operationId.asKey();
    }

    /** The Minecraft account that broke the block. */
    @NotNull
    public UUID getPlayerId() {
        return playerId;
    }

    /** The Skyblock-Core character (profile) that receives the delivery. */
    @NotNull
    public UUID getCharacterId() {
        return characterId;
    }

    @NotNull
    public RewardLocation getBlockDropLocation() {
        return blockDropLocation;
    }

    @NotNull
    public RewardLocation getOverflowDropLocation() {
        return overflowDropLocation;
    }

    @NotNull
    public List<BlockRewardItem> getRewards() {
        return copyRewards(rewards);
    }

    public long getRequestedAmount() {
        return requestedAmount;
    }

    /**
     * Splits every reward into stacks no larger than its maximum stack size, as the delivery service requires.
     */
    @NotNull
    public List<ItemStack> createDeliveryItems() {
        List<ItemStack> split = new ArrayList<>();
        for (BlockRewardItem reward : rewards) {
            ItemStack source = reward.getItemStack();
            int remaining = source.getAmount();
            int maximum = source.getMaxStackSize();
            if (maximum <= 0) {
                throw new IllegalArgumentException("Reward item has no valid maximum stack size");
            }
            while (remaining > 0) {
                ItemStack part = source.clone();
                int amount = Math.min(remaining, maximum);
                part.setAmount(amount);
                split.add(part);
                remaining -= amount;
            }
        }
        return split;
    }

    @Nullable
    BlockState getOriginalBlockState() {
        return originalBlockState;
    }

    @Nullable
    Player getOriginalPlayer() {
        return originalPlayer;
    }

    @NotNull
    private static List<BlockRewardItem> copyRewards(@NotNull List<BlockRewardItem> source) {
        Objects.requireNonNull(source, "source");
        List<BlockRewardItem> copy = new ArrayList<>(source.size());
        for (BlockRewardItem reward : source) {
            Objects.requireNonNull(reward, "rewards contains null");
            copy.add(new BlockRewardItem(reward.getItemStack(), reward.isDropNaturally()));
        }
        return Collections.unmodifiableList(copy);
    }
}
