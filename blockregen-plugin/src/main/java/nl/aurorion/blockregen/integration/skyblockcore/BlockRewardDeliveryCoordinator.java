package nl.aurorion.blockregen.integration.skyblockcore;

import nl.aurorion.blockregen.BlockRegenPlugin;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Routes the final item rewards of a block break either through the Skyblock-Core Item Stash (inventory
 * first, stash for overflow) or through BlockRegen's original path.
 *
 * <p>Guarantees: a batch is delivered exactly once by one path. A batch whose outcome is unknown stays
 * journaled as {@code PENDING_API} and is retried with the same idempotency key; a batch the service handed
 * back is journaled as {@code FALLBACK_REQUIRED} until BlockRegen delivered it itself (for example once its
 * world is loaded). Without Skyblock-Core, or with the integration disabled, nothing changes.
 */
public final class BlockRewardDeliveryCoordinator implements Listener {

    private static final String SKYBLOCK_CORE = "Skyblock-Core";

    private final BlockRegenPlugin plugin;
    private final PrimaryThreadExecutor primaryThread;
    private final BlockRewardFallback fallback;
    private final BlockRewardDeliveryGatewayFactory gatewayFactory;
    private final PendingBlockRewardStore store;
    private final Supplier<RewardOperationId> operationIds;
    private final Supplier<SkyblockCoreStashSettings> settingsLoader;
    private final BlockRewardNotifier notifier;
    private final CharacterIdResolver characterIds;

    private final Map<String, PendingBlockReward> pending = new ConcurrentHashMap<>();
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();
    // Operation keys contained in the journal file as last written.
    private final Set<String> journaled = ConcurrentHashMap.newKeySet();

    private volatile SkyblockCoreStashSettings settings;
    private volatile BlockRewardDeliveryGateway gateway;
    private volatile boolean started;
    private volatile boolean closed;
    private volatile boolean announcedGateway;

    public BlockRewardDeliveryCoordinator(@NotNull BlockRegenPlugin plugin) {
        this(plugin, new SkyblockCoreCharacterIds(plugin));
    }

    private BlockRewardDeliveryCoordinator(@NotNull BlockRegenPlugin plugin, @NotNull CharacterIdResolver characterIds) {
        this(plugin,
                new BukkitPrimaryThreadExecutor(plugin),
                new OriginalBlockRewardFallback(plugin, characterIds),
                new SkyblockCoreStashHookFactory(plugin),
                createStore(plugin),
                RewardOperationId::create,
                () -> SkyblockCoreStashSettings.load(plugin),
                new ConfigurableBlockRewardNotifier(),
                characterIds);
    }

    BlockRewardDeliveryCoordinator(@NotNull BlockRegenPlugin plugin,
                                   @NotNull PrimaryThreadExecutor primaryThread,
                                   @NotNull BlockRewardFallback fallback,
                                   @NotNull BlockRewardDeliveryGatewayFactory gatewayFactory,
                                   @Nullable PendingBlockRewardStore store,
                                   @NotNull Supplier<RewardOperationId> operationIds,
                                   @NotNull Supplier<SkyblockCoreStashSettings> settingsLoader,
                                   @NotNull BlockRewardNotifier notifier,
                                   @NotNull CharacterIdResolver characterIds) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.primaryThread = Objects.requireNonNull(primaryThread, "primaryThread");
        this.fallback = Objects.requireNonNull(fallback, "fallback");
        this.gatewayFactory = Objects.requireNonNull(gatewayFactory, "gatewayFactory");
        this.store = store;
        this.operationIds = Objects.requireNonNull(operationIds, "operationIds");
        this.settingsLoader = Objects.requireNonNull(settingsLoader, "settingsLoader");
        this.notifier = Objects.requireNonNull(notifier, "notifier");
        this.characterIds = Objects.requireNonNull(characterIds, "characterIds");
    }

    @Nullable
    private static PendingBlockRewardStore createStore(BlockRegenPlugin plugin) {
        try {
            return new PendingBlockRewardStore(plugin.getDataFolder(), new PaperItemStackCodec(), plugin.getLogger());
        } catch (Throwable failure) {
            plugin.getLogger().log(Level.WARNING, "Safe Item Stash recovery is unavailable; the optional hook will stay disabled.", failure);
            return null;
        }
    }

    public void start() {
        requirePrimaryThread("start BlockRegen reward delivery");
        if (started) {
            return;
        }
        closed = false;
        started = true;
        if (settings == null) {
            reload();
        }
        if (store != null) {
            for (PendingBlockReward saved : store.load()) {
                String key = saved.getRequest().getOperationKey();
                if (pending.putIfAbsent(key, saved) != null) {
                    plugin.getLogger().warning("Ignored duplicate pending reward " + key);
                }
                journaled.add(key);
            }
        }
        resumePending();
    }

    public void reload() {
        requirePrimaryThread("reload BlockRegen reward delivery");
        settings = settingsLoader.get();
        refreshGateway();
        if (started) {
            resumePending();
        }
    }

    /**
     * Delivers the final item rewards of one break. Safe to call from the async break pipeline.
     *
     * @return the operation id, or {@code null} when there was nothing to deliver.
     */
    @Nullable
    public RewardOperationId deliver(@NotNull Map<ItemStack, Boolean> finalRewards, @NotNull BlockState blockState, @NotNull Player player) {
        if (finalRewards.isEmpty()) {
            return null;
        }
        RewardOperationId operationId = operationIds.get();
        try {
            primaryThread.execute(() -> {
                UUID characterId = characterIds.characterId(player);
                BlockRewardDeliveryRequest request = BlockRewardDeliveryRequest.capture(operationId, finalRewards, blockState, player, characterId);
                if (request != null) {
                    submit(request);
                }
            });
        } catch (Throwable failure) {
            plugin.getLogger().log(Level.SEVERE, "Could not schedule final BlockRegen reward delivery " + operationId, failure);
        }
        return operationId;
    }

    void submit(@NotNull BlockRewardDeliveryRequest request) {
        requirePrimaryThread("submit a BlockRegen reward");
        SkyblockCoreStashSettings current = settings;
        if (closed || !started || current == null || !current.isEnabled()) {
            fallbackNow(request, BlockRewardFallback.Mode.ORIGINAL_DELIVERY, false);
            return;
        }
        if (store == null) {
            fallbackNow(request, BlockRewardFallback.Mode.ORIGINAL_DELIVERY, true);
            return;
        }
        BlockRewardDeliveryGateway currentGateway = gateway;
        try {
            if (currentGateway == null || !currentGateway.isAvailable()) {
                fallbackNow(request, BlockRewardFallback.Mode.ORIGINAL_DELIVERY, true);
                return;
            }
        } catch (Throwable failure) {
            disableGateway("Skyblock-Core ItemDeliveryApi availability check failed", failure);
            fallbackNow(request, BlockRewardFallback.Mode.ORIGINAL_DELIVERY, true);
            return;
        }
        pending.putIfAbsent(request.getOperationKey(), new PendingBlockReward(request, PendingBlockReward.State.PENDING_API));
        submitPending(pending.get(request.getOperationKey()), currentGateway);
    }

    private void submitPending(PendingBlockReward operation, BlockRewardDeliveryGateway currentGateway) {
        String key = operation.getRequest().getOperationKey();
        if (!inFlight.add(key)) {
            return;
        }
        try {
            CompletionStage<BlockRewardDeliveryOutcome> stage = currentGateway.deliver(operation.getRequest());
            if (stage == null) {
                throw new IllegalStateException("Item Stash hook returned no completion stage");
            }
            stage.whenComplete((outcome, failure) -> dispatchCompletion(key, outcome, failure));
        } catch (Throwable failure) {
            inFlight.remove(key);
            disableGateway("Skyblock-Core ItemDeliveryApi submission failed", failure);
            retainIndeterminate(operation);
        }
    }

    private void dispatchCompletion(String operationKey, BlockRewardDeliveryOutcome outcome, Throwable failure) {
        try {
            primaryThread.execute(() -> complete(operationKey, outcome, failure));
        } catch (Throwable rejected) {
            // The journal still holds the batch as PENDING_API; it is retried with the same key on start.
            plugin.getLogger().log(Level.WARNING, "Deferred processing Item Stash result " + operationKey + " until BlockRegen starts again.", rejected);
        }
    }

    private void complete(String operationKey, BlockRewardDeliveryOutcome outcome, Throwable failure) {
        requirePrimaryThread("complete a BlockRegen reward");
        inFlight.remove(operationKey);
        PendingBlockReward operation = pending.get(operationKey);
        if (operation == null || operation.getState() != PendingBlockReward.State.PENDING_API) {
            return;
        }
        BlockRewardDeliveryRequest request = operation.getRequest();
        boolean fullyAccepted = failure == null
                && outcome != null
                && request.getOperationKey().equals(outcome.getOperationKey())
                && outcome.isFullyAccepted()
                && outcome.getRequestedAmount() == request.getRequestedAmount()
                && outcome.getInventoryAmount() + outcome.getStashedAmount() == request.getRequestedAmount()
                && outcome.getUndeliveredAmount() == 0L;
        if (fullyAccepted) {
            if (pending.remove(operationKey, operation)) {
                savePendingIfJournaled(operationKey);
                if (outcome.getStashedAmount() > 0 && !outcome.isDuplicate() && settings != null) {
                    notifier.stashed(request, outcome.getStashedAmount(), settings);
                }
            }
        } else if (failure != null) {
            disableGateway("Skyblock-Core ItemDeliveryApi completed exceptionally", failure);
            retainIndeterminate(operation);
        } else if (outcome != null && outcome.isReturnedToSource()) {
            markAndRunFallback(operation, true);
        } else {
            plugin.getLogger().warning("Item Stash returned a non-atomic or unverifiable result for " + operationKey
                    + "; retaining the batch for an idempotent retry.");
            retainIndeterminate(operation);
        }
    }

    private void markAndRunFallback(PendingBlockReward operation, boolean notify) {
        PendingBlockReward fallbackOperation = operation.withState(PendingBlockReward.State.FALLBACK_REQUIRED);
        pending.put(operation.getRequest().getOperationKey(), fallbackOperation);
        fallbackNow(fallbackOperation.getRequest(), BlockRewardFallback.Mode.GUARANTEE_COMPLETE, notify);
    }

    private void retainIndeterminate(PendingBlockReward operation) {
        pending.put(operation.getRequest().getOperationKey(), operation.withState(PendingBlockReward.State.PENDING_API));
        savePending();
    }

    private void fallbackNow(BlockRewardDeliveryRequest request, BlockRewardFallback.Mode mode, boolean notify) {
        try {
            BlockRewardFallback.Result result = fallback.deliver(request, mode);
            if (result == BlockRewardFallback.Result.DELIVERED) {
                if (pending.remove(request.getOperationKey()) != null) {
                    savePendingIfJournaled(request.getOperationKey());
                }
                if (notify && settings != null) {
                    notifier.fallback(request, settings);
                }
                return;
            }
            pending.put(request.getOperationKey(), new PendingBlockReward(request, PendingBlockReward.State.FALLBACK_REQUIRED));
            savePending();
        } catch (Throwable failure) {
            pending.put(request.getOperationKey(), new PendingBlockReward(request, PendingBlockReward.State.FALLBACK_REQUIRED));
            savePending();
            plugin.getLogger().log(Level.SEVERE, "Original BlockRegen reward fallback failed for " + request.getOperationKey() + "; it remains queued.", failure);
        }
    }

    private void refreshGateway() {
        gateway = null;
        if (settings == null || !settings.isEnabled() || store == null) {
            return;
        }
        try {
            gateway = gatewayFactory.create();
            if (gateway != null && !announcedGateway) {
                announcedGateway = true;
                plugin.getLogger().info("Skyblock-Core Item Stash hook enabled; full inventories overflow into the stash.");
            }
        } catch (Throwable failure) {
            disableGateway("Could not initialize the Skyblock-Core Item Stash hook", failure);
        }
    }

    private void resumePending() {
        requirePrimaryThread("resume BlockRegen rewards");
        for (PendingBlockReward operation : new ArrayList<>(pending.values())) {
            if (operation.getState() == PendingBlockReward.State.FALLBACK_REQUIRED) {
                fallbackNow(operation.getRequest(), BlockRewardFallback.Mode.GUARANTEE_COMPLETE, false);
                continue;
            }
            BlockRewardDeliveryGateway currentGateway = gateway;
            if (settings == null || !settings.isEnabled() || currentGateway == null) {
                continue;
            }
            try {
                if (currentGateway.isAvailable()) {
                    submitPending(operation, currentGateway);
                }
            } catch (Throwable failure) {
                disableGateway("Could not resume the Skyblock-Core Item Stash hook", failure);
            }
        }
    }

    public void close() {
        requirePrimaryThread("close BlockRegen reward delivery");
        if (closed) {
            return;
        }
        for (PendingBlockReward operation : new ArrayList<>(pending.values())) {
            if (operation.getState() == PendingBlockReward.State.FALLBACK_REQUIRED) {
                fallbackNow(operation.getRequest(), BlockRewardFallback.Mode.GUARANTEE_COMPLETE, false);
            }
        }
        savePending();
        closed = true;
        started = false;
        gateway = null;
        inFlight.clear();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent ignored) {
        if (started && !closed) {
            resumePending();
        }
    }

    @EventHandler
    public void onSkyblockCoreEnable(PluginEnableEvent event) {
        if (SKYBLOCK_CORE.equals(event.getPlugin().getName()) && started && !closed) {
            refreshGateway();
            resumePending();
        }
    }

    @EventHandler
    public void onServiceRegister(ServiceRegisterEvent ignored) {
        if (started && !closed && settings != null && settings.isEnabled()) {
            refreshGateway();
            resumePending();
        }
    }

    int pendingCount() {
        return pending.size();
    }

    private void savePending() {
        if (store == null) {
            return;
        }
        ArrayList<PendingBlockReward> snapshot = new ArrayList<>(pending.values());
        store.save(snapshot);
        journaled.clear();
        for (PendingBlockReward operation : snapshot) {
            journaled.add(operation.getRequest().getOperationKey());
        }
    }

    /**
     * Rewrites the journal after a batch settled, but only when the file still lists it: otherwise a crash
     * would replay an already delivered fallback batch. Batches that never reached the journal (the normal
     * case) cost no disk write.
     */
    private void savePendingIfJournaled(String operationKey) {
        if (journaled.contains(operationKey)) {
            savePending();
        }
    }

    private void disableGateway(String message, Throwable failure) {
        gateway = null;
        announcedGateway = false;
        plugin.getLogger().log(Level.WARNING, message + "; BlockRegen will use its original reward path until reload.", unwrap(failure));
    }

    private static Throwable unwrap(Throwable failure) {
        Throwable current = failure;
        while ((current instanceof CompletionException || current instanceof ExecutionException) && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private void requirePrimaryThread(String action) {
        if (!primaryThread.isPrimaryThread()) {
            throw new IllegalStateException(action + " must run on the Bukkit primary thread");
        }
    }
}
