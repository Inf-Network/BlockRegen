package nl.aurorion.blockregen.integration.skyblockcore;

import org.jetbrains.annotations.Nullable;

public interface BlockRewardDeliveryGatewayFactory {

    /**
     * @return a gateway, or {@code null} when the delivery service is not installed or incompatible.
     */
    @Nullable
    BlockRewardDeliveryGateway create();
}
