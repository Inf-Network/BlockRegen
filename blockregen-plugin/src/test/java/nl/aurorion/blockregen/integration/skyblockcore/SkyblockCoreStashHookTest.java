package nl.aurorion.blockregen.integration.skyblockcore;

import net.infnetwork.skyblock.api.delivery.DeliveryResult;
import net.infnetwork.skyblock.api.delivery.DeliveryStatus;
import org.bukkit.Material;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkyblockCoreStashHookTest {

    private final World world = TestItems.world("mining");
    private final RewardLocation location = RewardLocation.capture(new org.bukkit.Location(world, 0, 0, 0));
    private final BlockRewardDeliveryRequest request = BlockRewardDeliveryRequest.restore(
            RewardOperationId.create(), UUID.randomUUID(), UUID.randomUUID(), location, location,
            Collections.singletonList(new BlockRewardItem(TestItems.item(Material.COBBLESTONE, 70, 64), false)));
    private final String key = request.getOperationKey();

    @Test
    void completedDeliveryIsFullyAccepted() {
        BlockRewardDeliveryOutcome outcome = SkyblockCoreStashHook.mapResult(request,
                new DeliveryResult(key, DeliveryStatus.COMPLETED, 70, 64, 6, 0, false));

        assertTrue(outcome.isFullyAccepted());
        assertFalse(outcome.isReturnedToSource());
        assertEquals(6, outcome.getStashedAmount());
    }

    @Test
    void rejectedBatchIsReturnedToSource() {
        BlockRewardDeliveryOutcome outcome = SkyblockCoreStashHook.mapResult(request,
                new DeliveryResult(key, DeliveryStatus.REJECTED, 70, 0, 0, 70, false));

        assertFalse(outcome.isFullyAccepted());
        assertTrue(outcome.isReturnedToSource());
    }

    @Test
    void partialOrForeignResultsAreNeitherAcceptedNorReturned() {
        BlockRewardDeliveryOutcome partial = SkyblockCoreStashHook.mapResult(request,
                new DeliveryResult(key, DeliveryStatus.PARTIAL, 70, 64, 0, 6, false));
        BlockRewardDeliveryOutcome foreign = SkyblockCoreStashHook.mapResult(request,
                new DeliveryResult("blockregen:" + UUID.randomUUID(), DeliveryStatus.COMPLETED, 70, 70, 0, 0, false));

        assertFalse(partial.isFullyAccepted());
        assertFalse(partial.isReturnedToSource());
        assertFalse(foreign.isFullyAccepted());
        assertFalse(foreign.isReturnedToSource());
    }

    @Test
    void deliveryItemsAreSplitIntoValidStacks() {
        assertEquals(2, request.createDeliveryItems().size());
        assertEquals(64, request.createDeliveryItems().get(0).getAmount());
        assertEquals(6, request.createDeliveryItems().get(1).getAmount());
    }
}
