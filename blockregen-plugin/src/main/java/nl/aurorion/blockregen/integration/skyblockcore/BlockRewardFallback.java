package nl.aurorion.blockregen.integration.skyblockcore;

import org.jetbrains.annotations.NotNull;

public interface BlockRewardFallback {

    enum Mode {
        /** Same tick as the break: behave exactly like stock BlockRegen (honours Drop-Items-When-Full). */
        ORIGINAL_DELIVERY,
        /** Recovery of a returned/persisted batch: never lose items, drop overflow instead. */
        GUARANTEE_COMPLETE
    }

    enum Result {
        DELIVERED,
        DEFERRED_WORLD_UNAVAILABLE
    }

    @NotNull
    Result deliver(@NotNull BlockRewardDeliveryRequest request, @NotNull Mode mode);
}
