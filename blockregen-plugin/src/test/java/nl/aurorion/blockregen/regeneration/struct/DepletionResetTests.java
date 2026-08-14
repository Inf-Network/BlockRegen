package nl.aurorion.blockregen.regeneration.struct;

import com.cryptomorin.xseries.XMaterial;
import com.google.gson.Gson;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DepletionResetTests {

    @Test
    void persistenceRoundTripKeepsLocationMaterialsAndRemainingTime() {
        World world = mock(World.class);
        when(world.getName()).thenReturn("mine_world");

        Block block = mock(Block.class);
        when(block.getWorld()).thenReturn(world);
        when(block.getX()).thenReturn(12);
        when(block.getY()).thenReturn(64);
        when(block.getZ()).thenReturn(-8);

        DepletionReset original = new DepletionReset(block, XMaterial.BEDROCK, XMaterial.STONE, 5_000L);
        Gson gson = new Gson();
        DepletionReset restored = gson.fromJson(gson.toJson(original), DepletionReset.class);

        assertEquals("mine_world", restored.getLocation().getWorld());
        assertEquals(12, restored.getLocation().getX());
        assertEquals(64, restored.getLocation().getY());
        assertEquals(-8, restored.getLocation().getZ());
        assertEquals(XMaterial.BEDROCK, restored.getExhaustedMaterial());
        assertEquals(XMaterial.STONE, restored.getResetMaterial());
        assertEquals(5_000L, restored.getTimeLeft());
    }
}
