package nl.aurorion.blockregen.integration.skyblockcore;

import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

public final class BlockRewardItem {

    private final ItemStack itemStack;
    private final boolean dropNaturally;

    public BlockRewardItem(@NotNull ItemStack itemStack, boolean dropNaturally) {
        this.itemStack = Objects.requireNonNull(itemStack, "itemStack").clone();
        this.dropNaturally = dropNaturally;
    }

    @NotNull
    public ItemStack getItemStack() {
        return itemStack.clone();
    }

    public boolean isDropNaturally() {
        return dropNaturally;
    }
}
