package nl.aurorion.blockregen.integration.skyblockcore;

import org.jetbrains.annotations.NotNull;

import java.util.concurrent.CompletionStage;

/**
 * Delivers one final BlockRegen reward batch through an external, idempotent delivery service.
 */
public interface BlockRewardDeliveryGateway {

    boolean isAvailable();

    @NotNull
    CompletionStage<BlockRewardDeliveryOutcome> deliver(@NotNull BlockRewardDeliveryRequest request);
}
