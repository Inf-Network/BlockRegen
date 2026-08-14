package nl.aurorion.blockregen.region.struct;

import com.cryptomorin.xseries.XMaterial;
import nl.aurorion.blockregen.material.BlockRegenMaterial;
import nl.aurorion.blockregen.preset.material.TargetMaterial;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class RegenerationRegionTests {

    private World world;
    private Block original;
    private Block candidate;
    private BlockRegenMaterial replacement;
    private RegenerationRegion region;

    @BeforeEach
    void setUp() {
        world = mock(World.class);
        original = blockAt(0, 64, 0);
        candidate = blockAt(1, 64, 0);
        replacement = mock(BlockRegenMaterial.class);

        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(world.getBlockAt(1, 64, 0)).thenReturn(candidate);

        region = new RegenerationRegion("mine",
                new Location(world, 0, 64, 0),
                new Location(world, 1, 64, 0));
    }

    @Test
    void fixedModeAlwaysUsesOriginalBlock() {
        Block selected = region.selectRespawnBlock(original, replacement, mock(Random.class), block -> true);

        assertSame(original, selected);
        verifyNoInteractions(replacement);
    }

    @Test
    void respawnModeParsingIsCaseInsensitive() {
        assertEquals(RespawnMode.FIXED, RespawnMode.parse(null));
        assertEquals(RespawnMode.FIXED, RespawnMode.parse(" fixed "));
        assertEquals(RespawnMode.RANDOM, RespawnMode.parse("random"));
    }

    @Test
    void respawnModeParsingRejectsUnknownValues() {
        assertThrows(IllegalArgumentException.class, () -> RespawnMode.parse("somewhere"));
    }

    @Test
    void randomModeSelectsEligibleLoadedCandidate() {
        region.setRespawnMode(RespawnMode.RANDOM);
        region.setRandomAttempts(1);
        when(replacement.check(candidate)).thenReturn(true);

        Random random = coordinates(1, 0, 0);
        Block selected = region.selectRespawnBlock(original, replacement, random, block -> true);

        assertSame(candidate, selected);
    }

    @Test
    void randomModeSkipsOriginWhenDisabled() {
        region.setRespawnMode(RespawnMode.RANDOM);
        region.setRandomAttempts(2);
        region.setRandomAllowOrigin(false);
        when(replacement.check(candidate)).thenReturn(true);

        Random random = coordinates(0, 0, 0, 1, 0, 0);
        Block selected = region.selectRespawnBlock(original, replacement, random, block -> true);

        assertSame(candidate, selected);
        verify(world, never()).getBlockAt(0, 64, 0);
    }

    @Test
    void explicitEligibleBlocksOverrideReplacementMaterial() {
        region.setRespawnMode(RespawnMode.RANDOM);
        region.setRandomAttempts(1);

        BlockRegenMaterial explicitEligible = mock(BlockRegenMaterial.class);
        when(explicitEligible.check(candidate)).thenReturn(true);
        region.setRandomEligibleBlocks(TargetMaterial.of(explicitEligible));

        Block selected = region.selectRespawnBlock(original, replacement, coordinates(1, 0, 0), block -> true);

        assertSame(candidate, selected);
        verifyNoInteractions(replacement);
    }

    @Test
    void randomModeFallsBackToOriginWhenNoCandidateIsAvailable() {
        region.setRespawnMode(RespawnMode.RANDOM);
        region.setRandomAttempts(1);
        when(replacement.check(candidate)).thenReturn(true);

        Block selected = region.selectRespawnBlock(original, replacement, coordinates(1, 0, 0), block -> false);

        assertSame(original, selected);
    }

    @Test
    void randomCandidateLookupCanReportTemporaryExhaustion() {
        region.setRespawnMode(RespawnMode.RANDOM);
        region.setRandomAttempts(1);
        when(replacement.check(candidate)).thenReturn(true);

        Block selected = region.findRespawnBlock(original, replacement, coordinates(1, 0, 0), block -> false);

        assertNull(selected);
    }

    @Test
    void depletionChainOnlyActivatesInRandomMode() {
        region.setDepletionChainEnabled(true);

        assertFalse(region.isDepletionChainActive());
        assertNull(region.getNextDepletionMaterial(XMaterial.STONE));

        region.setRespawnMode(RespawnMode.RANDOM);

        assertTrue(region.isDepletionChainActive());
    }

    @Test
    void depletionChainMovesBaseToWornAndWornToExhausted() {
        region.setRespawnMode(RespawnMode.RANDOM);
        region.setDepletionChainEnabled(true);

        assertEquals(XMaterial.COBBLESTONE, region.getNextDepletionMaterial(XMaterial.STONE));
        assertEquals(XMaterial.BEDROCK, region.getNextDepletionMaterial(XMaterial.COBBLESTONE));
        assertNull(region.getNextDepletionMaterial(XMaterial.BEDROCK));
        assertNull(region.getNextDepletionMaterial(XMaterial.DIRT));
    }

    @Test
    void depletionResetDelayIsClamped() {
        region.setDepletionResetDelay(0);
        assertEquals(1, region.getDepletionResetDelay());

        region.setDepletionResetDelay(Integer.MAX_VALUE);
        assertEquals(RegenerationRegion.MAX_DEPLETION_RESET_DELAY, region.getDepletionResetDelay());
    }

    private Block blockAt(int x, int y, int z) {
        Block block = mock(Block.class);
        when(block.getWorld()).thenReturn(world);
        when(block.getX()).thenReturn(x);
        when(block.getY()).thenReturn(y);
        when(block.getZ()).thenReturn(z);
        return block;
    }

    private static Random coordinates(int... values) {
        Random random = mock(Random.class);
        org.mockito.stubbing.OngoingStubbing<Integer> stubbing = when(random.nextInt(anyInt()));
        for (int value : values) {
            stubbing = stubbing.thenReturn(value);
        }
        return random;
    }
}
