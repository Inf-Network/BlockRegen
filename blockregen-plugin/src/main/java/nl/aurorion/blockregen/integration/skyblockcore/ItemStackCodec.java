package nl.aurorion.blockregen.integration.skyblockcore;

import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

interface ItemStackCodec {

    @NotNull
    String encode(@NotNull ItemStack itemStack);

    @NotNull
    ItemStack decode(@NotNull String encoded);
}
