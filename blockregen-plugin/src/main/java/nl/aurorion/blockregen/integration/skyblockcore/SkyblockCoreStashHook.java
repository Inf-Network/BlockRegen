package nl.aurorion.blockregen.integration.skyblockcore;

import net.infnetwork.skyblock.api.delivery.CapacityPolicy;
import net.infnetwork.skyblock.api.delivery.DeliveryAtomicity;
import net.infnetwork.skyblock.api.delivery.DeliveryPolicy;
import net.infnetwork.skyblock.api.delivery.DeliveryRequest;
import net.infnetwork.skyblock.api.delivery.DeliveryResult;
import net.infnetwork.skyblock.api.delivery.DeliveryStatus;
import net.infnetwork.skyblock.api.delivery.ItemDeliveryApi;
import nl.aurorion.blockregen.BlockRegenPlugin;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.concurrent.CompletionStage;

/**
 * Delivers reward batches through Skyblock-Core's {@link ItemDeliveryApi}: inventory first, stash for the
 * overflow, all-or-nothing, and handed back to BlockRegen when the stash cannot take the whole batch.
 *
 * <p>Links against the Skyblock-Core API, so it is only instantiated reflectively by
 * {@link SkyblockCoreStashHookFactory} after Skyblock-Core is enabled.
 */
public final class SkyblockCoreStashHook implements BlockRewardDeliveryGateway {

    private static final String SKYBLOCK_CORE = "Skyblock-Core";
    static final String SOURCE = "blockregen";

    private final BlockRegenPlugin plugin;

    public SkyblockCoreStashHook(@NotNull BlockRegenPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        // Fail fast inside the factory's try block when the installed Core has a different API.
        ItemDeliveryApi.class.getName();
    }

    @Override
    public boolean isAvailable() {
        Plugin core = plugin.getServer().getPluginManager().getPlugin(SKYBLOCK_CORE);
        return core != null && core.isEnabled() && Bukkit.getServicesManager().load(ItemDeliveryApi.class) != null;
    }

    @Override
    public @NotNull CompletionStage<BlockRewardDeliveryOutcome> deliver(@NotNull BlockRewardDeliveryRequest reward) {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("Skyblock-Core reward delivery must run on the Bukkit primary thread");
        }
        ItemDeliveryApi api = Bukkit.getServicesManager().load(ItemDeliveryApi.class);
        if (api == null) {
            throw new IllegalStateException("Skyblock-Core ItemDeliveryApi is unavailable");
        }
        DeliveryRequest request = new DeliveryRequest(reward.getCharacterId(), SOURCE, reward.getOperationKey(),
                reward.createDeliveryItems(), DeliveryPolicy.INVENTORY_THEN_STASH,
                DeliveryAtomicity.REQUIRE_ALL, CapacityPolicy.REJECT_TO_SOURCE);
        CompletionStage<DeliveryResult> stage = api.deliver(request);
        if (stage == null) {
            throw new IllegalStateException("Skyblock-Core returned no delivery stage");
        }
        return stage.thenApply(result -> mapResult(reward, result));
    }

    @NotNull
    static BlockRewardDeliveryOutcome mapResult(@NotNull BlockRewardDeliveryRequest request, @NotNull DeliveryResult result) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(result, "result");
        long expected = request.getRequestedAmount();
        boolean sameOperation = request.getOperationKey().equals(result.operationKey());
        boolean complete = sameOperation
                && result.status() == DeliveryStatus.COMPLETED
                && result.requestedAmount() == expected
                && result.deliveredAmount() == expected
                && result.undeliveredAmount() == 0L;
        boolean returnedToSource = sameOperation
                && (result.status() == DeliveryStatus.REJECTED || result.status() == DeliveryStatus.FAILED)
                && result.requestedAmount() == expected
                && result.deliveredAmount() == 0L
                && result.undeliveredAmount() == expected;
        return new BlockRewardDeliveryOutcome(result.operationKey(), complete, result.requestedAmount(),
                result.inventoryAmount(), result.stashedAmount(), result.undeliveredAmount(),
                returnedToSource, result.duplicate());
    }
}
