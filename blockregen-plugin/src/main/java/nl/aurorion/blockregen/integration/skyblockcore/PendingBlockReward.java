package nl.aurorion.blockregen.integration.skyblockcore;

import org.jetbrains.annotations.NotNull;

import java.util.Objects;

final class PendingBlockReward {

    enum State {
        /** Submitted to (or waiting to be retried against) the delivery service; outcome unknown. */
        PENDING_API,
        /** The service returned the batch; it must be delivered by BlockRegen's own path. */
        FALLBACK_REQUIRED
    }

    private final BlockRewardDeliveryRequest request;
    private final State state;

    PendingBlockReward(@NotNull BlockRewardDeliveryRequest request, @NotNull State state) {
        this.request = Objects.requireNonNull(request, "request");
        this.state = Objects.requireNonNull(state, "state");
    }

    @NotNull
    BlockRewardDeliveryRequest getRequest() {
        return request;
    }

    @NotNull
    State getState() {
        return state;
    }

    @NotNull
    PendingBlockReward withState(@NotNull State newState) {
        return new PendingBlockReward(request, newState);
    }
}
