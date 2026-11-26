package nl.aurorion.blockregen.integration.skyblockcore;

import org.jetbrains.annotations.NotNull;

interface BlockRewardNotifier {

    void stashed(@NotNull BlockRewardDeliveryRequest request, long amount, @NotNull SkyblockCoreStashSettings settings);

    void fallback(@NotNull BlockRewardDeliveryRequest request, @NotNull SkyblockCoreStashSettings settings);
}
