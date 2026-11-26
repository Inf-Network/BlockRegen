package nl.aurorion.blockregen.integration.skyblockcore;

import nl.aurorion.blockregen.BlockRegenPlugin;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BlockRewardDeliveryCoordinatorTest {

    @TempDir
    File dataFolder;

    private final UUID account = UUID.randomUUID();
    private final UUID character = UUID.randomUUID();
    private final World world = TestItems.world("mining_cave");
    private final Player player = TestItems.player(account, world);
    private final BlockState block = TestItems.block(world);

    private BlockRegenPlugin plugin;
    private FakeGateway gateway;
    private FakeFallback fallback;
    private FakeNotifier notifier;

    @BeforeEach
    void setUp() {
        plugin = mock(BlockRegenPlugin.class);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("BlockRegenTest"));
        gateway = new FakeGateway();
        fallback = new FakeFallback();
        notifier = new FakeNotifier();
    }

    @Test
    void deliversToTheActiveCharacterAndSkipsTheFallback() {
        BlockRewardDeliveryCoordinator coordinator = coordinator(true, gateway);
        coordinator.start();

        coordinator.deliver(drops(), block, player);
        BlockRewardDeliveryRequest sent = gateway.requests.get(0);
        gateway.complete(0, accepted(sent, 2));

        assertEquals(character, sent.getCharacterId());
        assertEquals(account, sent.getPlayerId());
        assertTrue(fallback.calls.isEmpty());
        assertEquals(2L, notifier.stashed);
        assertEquals(0, coordinator.pendingCount());
    }

    @Test
    void returnedBatchIsDeliveredByBlockRegenExactlyOnce() {
        BlockRewardDeliveryCoordinator coordinator = coordinator(true, gateway);
        coordinator.start();

        coordinator.deliver(drops(), block, player);
        BlockRewardDeliveryRequest sent = gateway.requests.get(0);
        gateway.complete(0, new BlockRewardDeliveryOutcome(sent.getOperationKey(), false,
                sent.getRequestedAmount(), 0, 0, sent.getRequestedAmount(), true, false));

        assertEquals(1, fallback.calls.size());
        assertEquals(BlockRewardFallback.Mode.GUARANTEE_COMPLETE, fallback.modes.get(0));
        assertEquals(0, coordinator.pendingCount());
    }

    @Test
    void unknownOutcomeIsJournaledAndRetriedWithTheSameKeyAfterRestart() {
        BlockRewardDeliveryCoordinator first = coordinator(true, gateway);
        first.start();
        first.deliver(drops(), block, player);
        String key = gateway.requests.get(0).getOperationKey();
        gateway.fail(0, new IllegalStateException("database timeout"));

        assertEquals(1, first.pendingCount());
        assertTrue(journalText().contains(key));
        first.close();

        FakeGateway restarted = new FakeGateway();
        BlockRewardDeliveryCoordinator second = coordinator(true, restarted);
        second.start();

        assertEquals(1, restarted.requests.size());
        BlockRewardDeliveryRequest retried = restarted.requests.get(0);
        assertEquals(key, retried.getOperationKey());
        assertEquals(character, retried.getCharacterId());
        restarted.complete(0, accepted(retried, 0));

        assertEquals(0, second.pendingCount());
        assertFalse(journalText().contains(key), "a settled journaled batch must leave the journal");
        assertTrue(fallback.calls.isEmpty());
    }

    @Test
    void disabledIntegrationKeepsTheOriginalPath() {
        BlockRewardDeliveryCoordinator coordinator = coordinator(false, gateway);
        coordinator.start();

        coordinator.deliver(drops(), block, player);

        assertTrue(gateway.requests.isEmpty());
        assertEquals(BlockRewardFallback.Mode.ORIGINAL_DELIVERY, fallback.modes.get(0));
        assertEquals(0, notifier.fallbacks, "disabled integration is silent");
    }

    @Test
    void missingSkyblockCoreFallsBackAndTellsThePlayer() {
        BlockRewardDeliveryCoordinator coordinator = coordinator(true, null);
        coordinator.start();

        coordinator.deliver(drops(), block, player);

        assertEquals(BlockRewardFallback.Mode.ORIGINAL_DELIVERY, fallback.modes.get(0));
        assertEquals(1, notifier.fallbacks);
    }

    @Test
    void legacyJournalReadsTheAccountAsCharacter() throws Exception {
        String key = RewardOperationId.create().asKey();
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("version", 1);
        Map<String, Object> operation = new LinkedHashMap<>();
        operation.put("operation-key", key);
        operation.put("recipient", account.toString());
        operation.put("state", "PENDING_API");
        for (String prefix : new String[]{"block", "overflow"}) {
            operation.put(prefix + "-world-id", world.getUID().toString());
            operation.put(prefix + "-world", world.getName());
            operation.put(prefix + "-x", 1.0);
            operation.put(prefix + "-y", 2.0);
            operation.put(prefix + "-z", 3.0);
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("item", "DIAMOND:2:64");
        item.put("drop-naturally", false);
        List<Map<String, Object>> rewards = new ArrayList<>();
        rewards.add(item);
        operation.put("rewards", rewards);
        List<Map<String, Object>> operations = new ArrayList<>();
        operations.add(operation);
        yaml.set("operations", operations);
        yaml.save(new File(dataFolder, PendingBlockRewardStore.FILE_NAME));

        List<PendingBlockReward> loaded = store().load();

        assertEquals(1, loaded.size());
        BlockRewardDeliveryRequest request = loaded.get(0).getRequest();
        assertEquals(key, request.getOperationKey());
        assertEquals(account, request.getPlayerId());
        assertEquals(account, request.getCharacterId());
        assertEquals(2L, request.getRequestedAmount());
    }

    private BlockRewardDeliveryCoordinator coordinator(boolean enabled, BlockRewardDeliveryGateway gatewayOrNull) {
        YamlConfiguration config = new YamlConfiguration();
        config.set(SkyblockCoreStashSettings.ROOT + ".enabled", enabled);
        SkyblockCoreStashSettings settings = SkyblockCoreStashSettings.from(config);
        return new BlockRewardDeliveryCoordinator(plugin, new DirectExecutor(), fallback, () -> gatewayOrNull,
                store(), RewardOperationId::create, () -> settings, notifier, ignored -> character);
    }

    private PendingBlockRewardStore store() {
        return new PendingBlockRewardStore(dataFolder, new TestItems.FakeCodec(), Logger.getLogger("BlockRegenTest"));
    }

    private Map<ItemStack, Boolean> drops() {
        Map<ItemStack, Boolean> drops = new LinkedHashMap<>();
        drops.put(TestItems.item(Material.COBBLESTONE, 3, 64), false);
        drops.put(TestItems.item(Material.COAL, 1, 64), true);
        return drops;
    }

    private String journalText() {
        File file = new File(dataFolder, PendingBlockRewardStore.FILE_NAME);
        if (!file.isFile()) {
            return "";
        }
        return YamlConfiguration.loadConfiguration(file).saveToString();
    }

    private static BlockRewardDeliveryOutcome accepted(BlockRewardDeliveryRequest request, long stashed) {
        long total = request.getRequestedAmount();
        return new BlockRewardDeliveryOutcome(request.getOperationKey(), true, total, total - stashed, stashed, 0, false, false);
    }

    private static final class DirectExecutor implements PrimaryThreadExecutor {
        @Override
        public boolean isPrimaryThread() {
            return true;
        }

        @Override
        public void execute(@NotNull Runnable action) {
            action.run();
        }
    }

    private static final class FakeGateway implements BlockRewardDeliveryGateway {
        final List<BlockRewardDeliveryRequest> requests = new ArrayList<>();
        final List<CompletableFuture<BlockRewardDeliveryOutcome>> futures = new ArrayList<>();

        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public @NotNull CompletionStage<BlockRewardDeliveryOutcome> deliver(@NotNull BlockRewardDeliveryRequest request) {
            CompletableFuture<BlockRewardDeliveryOutcome> future = new CompletableFuture<>();
            requests.add(request);
            futures.add(future);
            return future;
        }

        void complete(int index, BlockRewardDeliveryOutcome outcome) {
            futures.get(index).complete(outcome);
        }

        void fail(int index, Throwable failure) {
            futures.get(index).completeExceptionally(failure);
        }
    }

    private static final class FakeFallback implements BlockRewardFallback {
        final List<BlockRewardDeliveryRequest> calls = new ArrayList<>();
        final List<Mode> modes = new ArrayList<>();

        @Override
        public @NotNull Result deliver(@NotNull BlockRewardDeliveryRequest request, @NotNull Mode mode) {
            calls.add(request);
            modes.add(mode);
            return Result.DELIVERED;
        }
    }

    private static final class FakeNotifier implements BlockRewardNotifier {
        long stashed;
        int fallbacks;

        @Override
        public void stashed(@NotNull BlockRewardDeliveryRequest request, long amount, @NotNull SkyblockCoreStashSettings settings) {
            stashed += amount;
        }

        @Override
        public void fallback(@NotNull BlockRewardDeliveryRequest request, @NotNull SkyblockCoreStashSettings settings) {
            fallbacks++;
        }
    }
}
