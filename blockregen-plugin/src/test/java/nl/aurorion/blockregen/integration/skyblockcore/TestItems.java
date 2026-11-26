package nl.aurorion.blockregen.integration.skyblockcore;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * ItemStack / world fakes that work without a running server.
 */
final class TestItems {

    private TestItems() {
    }

    /** A mocked ItemStack whose amount, clone and max stack size behave like the real thing. */
    static ItemStack item(Material type, int amount, int maxStack) {
        ItemStack item = mock(ItemStack.class);
        int[] current = {amount};
        when(item.getType()).thenReturn(type);
        when(item.getAmount()).thenAnswer(invocation -> current[0]);
        when(item.getMaxStackSize()).thenReturn(maxStack);
        doAnswer(invocation -> {
            current[0] = invocation.getArgument(0);
            return null;
        }).when(item).setAmount(anyInt());
        when(item.clone()).thenAnswer(invocation -> item(type, current[0], maxStack));
        return item;
    }

    static World world(String name) {
        World world = mock(World.class);
        UUID id = UUID.nameUUIDFromBytes(name.getBytes());
        when(world.getUID()).thenReturn(id);
        when(world.getName()).thenReturn(name);
        return world;
    }

    static Player player(UUID accountId, World world) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(accountId);
        when(player.getLocation()).thenReturn(new Location(world, 1, 64, 1));
        when(player.isOnline()).thenReturn(true);
        return player;
    }

    static BlockState block(World world) {
        BlockState state = mock(BlockState.class);
        when(state.getLocation()).thenReturn(new Location(world, 10, 60, 10));
        when(state.getWorld()).thenReturn(world);
        return state;
    }

    /** Encodes as "TYPE:amount:max" so stored batches round-trip without Paper. */
    static final class FakeCodec implements ItemStackCodec {
        @Override
        public String encode(ItemStack itemStack) {
            return itemStack.getType().name() + ":" + itemStack.getAmount() + ":" + itemStack.getMaxStackSize();
        }

        @Override
        public ItemStack decode(String encoded) {
            String[] parts = encoded.split(":");
            return item(Material.valueOf(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        }
    }
}
