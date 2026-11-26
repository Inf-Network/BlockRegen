package nl.aurorion.blockregen.integration.skyblockcore;

import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Service-independent view of a delivery result.
 */
public final class BlockRewardDeliveryOutcome {

    private final String operationKey;
    private final boolean fullyAccepted;
    private final long requestedAmount;
    private final long inventoryAmount;
    private final long stashedAmount;
    private final long undeliveredAmount;
    private final boolean returnedToSource;
    private final boolean duplicate;

    public BlockRewardDeliveryOutcome(@NotNull String operationKey, boolean fullyAccepted, long requestedAmount,
                                      long inventoryAmount, long stashedAmount, long undeliveredAmount,
                                      boolean returnedToSource, boolean duplicate) {
        this.operationKey = Objects.requireNonNull(operationKey, "operationKey");
        this.fullyAccepted = fullyAccepted;
        this.requestedAmount = requestedAmount;
        this.inventoryAmount = inventoryAmount;
        this.stashedAmount = stashedAmount;
        this.undeliveredAmount = undeliveredAmount;
        this.returnedToSource = returnedToSource;
        this.duplicate = duplicate;
    }

    @NotNull
    public String getOperationKey() {
        return operationKey;
    }

    /** Every item reached the inventory or the stash. */
    public boolean isFullyAccepted() {
        return fullyAccepted;
    }

    public long getRequestedAmount() {
        return requestedAmount;
    }

    public long getInventoryAmount() {
        return inventoryAmount;
    }

    public long getStashedAmount() {
        return stashedAmount;
    }

    public long getUndeliveredAmount() {
        return undeliveredAmount;
    }

    /** Nothing was delivered and the whole batch was handed back, so BlockRegen may deliver it itself. */
    public boolean isReturnedToSource() {
        return returnedToSource;
    }

    public boolean isDuplicate() {
        return duplicate;
    }
}
