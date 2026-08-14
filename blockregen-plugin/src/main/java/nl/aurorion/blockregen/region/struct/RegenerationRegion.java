package nl.aurorion.blockregen.region.struct;

import com.cryptomorin.xseries.XMaterial;
import lombok.Getter;
import lombok.Setter;
import nl.aurorion.blockregen.material.BlockRegenMaterial;
import nl.aurorion.blockregen.preset.material.TargetMaterial;
import nl.aurorion.blockregen.util.Locations;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Random;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public class RegenerationRegion extends RegenerationArea {

    public static final int DEFAULT_RANDOM_ATTEMPTS = 128;
    public static final int MAX_RANDOM_ATTEMPTS = 10_000;
    public static final int DEFAULT_DEPLETION_RESET_DELAY = 5;
    public static final int MAX_DEPLETION_RESET_DELAY = 86_400;

    @Getter
    private final Location min;
    @Getter
    private final Location max;

    @Getter
    @Setter
    private RespawnMode respawnMode = RespawnMode.FIXED;

    @Getter
    @Setter
    @Nullable
    private TargetMaterial randomEligibleBlocks;

    @Getter
    private int randomAttempts = DEFAULT_RANDOM_ATTEMPTS;

    @Getter
    @Setter
    private boolean randomAllowOrigin = false;

    @Getter
    @Setter
    private boolean depletionChainEnabled = false;

    @Getter
    @Setter
    private XMaterial depletionBaseBlock = XMaterial.STONE;

    @Getter
    @Setter
    private XMaterial depletionWornBlock = XMaterial.COBBLESTONE;

    @Getter
    @Setter
    private XMaterial depletionExhaustedBlock = XMaterial.BEDROCK;

    @Getter
    private int depletionResetDelay = DEFAULT_DEPLETION_RESET_DELAY;

    public RegenerationRegion(String name, Location min, Location max) {
        super(name);
        this.min = min;
        this.max = max;
    }

    @Override
    public boolean contains(@NotNull Block block) {
        // Check world
        if (max.getWorld() != null && !max.getWorld().equals(block.getWorld())) {
            return false;
        }

        // Check coordinates
        return block.getX() <= max.getX() && block.getX() >= min.getX()
                && block.getZ() <= max.getZ() && block.getZ() >= min.getZ()
                && block.getY() <= max.getY() && block.getY() >= min.getY();
    }

    public void setRandomAttempts(int randomAttempts) {
        this.randomAttempts = Math.max(1, Math.min(MAX_RANDOM_ATTEMPTS, randomAttempts));
    }

    public void setDepletionResetDelay(int depletionResetDelay) {
        this.depletionResetDelay = Math.max(1, Math.min(MAX_DEPLETION_RESET_DELAY, depletionResetDelay));
    }

    public boolean isDepletionChainActive() {
        return depletionChainEnabled && respawnMode == RespawnMode.RANDOM;
    }

    @Nullable
    public XMaterial getNextDepletionMaterial(@NotNull XMaterial current) {
        if (!isDepletionChainActive()) {
            return null;
        }

        if (current == depletionBaseBlock) {
            return depletionWornBlock;
        }
        if (current == depletionWornBlock) {
            return depletionExhaustedBlock;
        }
        return null;
    }

    /**
     * Resolve a destination for a completed regeneration process.
     *
     * <p>RANDOM mode samples coordinates uniformly from this region. A sampled block must match either
     * {@code Random-Respawn.Eligible-Blocks}, or the process replacement material when no explicit list is
     * configured. If no valid destination is found, the original block is returned so resources cannot silently
     * disappear because of a bad or temporarily exhausted candidate pool.</p>
     */
    @NotNull
    public Block selectRespawnBlock(@NotNull Block original,
                                    @NotNull BlockRegenMaterial replacementMaterial,
                                    @NotNull Random random,
                                    @NotNull Predicate<Block> isAvailable) {
        Block selected = findRespawnBlock(original, replacementMaterial, random, isAvailable);
        return selected == null ? original : selected;
    }

    /**
     * Find a valid RANDOM destination, returning {@code null} when the candidate pool is temporarily exhausted.
     */
    @Nullable
    public Block findRespawnBlock(@NotNull Block original,
                                  @NotNull BlockRegenMaterial replacementMaterial,
                                  @NotNull Random random,
                                  @NotNull Predicate<Block> isAvailable) {
        if (respawnMode != RespawnMode.RANDOM) {
            return original;
        }

        World world = original.getWorld();
        int minX = Math.min(min.getBlockX(), max.getBlockX());
        int maxX = Math.max(min.getBlockX(), max.getBlockX());
        int minY = Math.min(min.getBlockY(), max.getBlockY());
        int maxY = Math.max(min.getBlockY(), max.getBlockY());
        int minZ = Math.min(min.getBlockZ(), max.getBlockZ());
        int maxZ = Math.max(min.getBlockZ(), max.getBlockZ());

        for (int attempt = 0; attempt < randomAttempts; attempt++) {
            int x = nextCoordinate(random, minX, maxX);
            int y = nextCoordinate(random, minY, maxY);
            int z = nextCoordinate(random, minZ, maxZ);

            if (!randomAllowOrigin && sameCoordinates(original, x, y, z)) {
                continue;
            }

            // Do not synchronously load remote chunks just to look for a random candidate.
            if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }

            Block candidate = world.getBlockAt(x, y, z);
            boolean eligible = randomEligibleBlocks == null
                    ? replacementMaterial.check(candidate)
                    : randomEligibleBlocks.matches(candidate);

            if (eligible && isAvailable.test(candidate)) {
                return candidate;
            }
        }

        return null;
    }

    private static boolean sameCoordinates(Block block, int x, int y, int z) {
        return block.getX() == x && block.getY() == y && block.getZ() == z;
    }

    private static int nextCoordinate(Random random, int min, int max) {
        long range = (long) max - min + 1L;
        if (range <= Integer.MAX_VALUE) {
            return min + random.nextInt((int) range);
        }

        return (int) (min + (long) (random.nextDouble() * range));
    }

    @Override
    public void serialize(ConfigurationSection section) {
        super.serialize(section);
        section.set("Min", Locations.locationToString(this.min));
        section.set("Max", Locations.locationToString(this.max));
        section.set("Respawn-Mode", this.respawnMode.name());
        section.set("Random-Respawn.Attempts", this.randomAttempts);
        section.set("Random-Respawn.Allow-Origin", this.randomAllowOrigin);
        section.set("Random-Respawn.Eligible-Blocks", this.randomEligibleBlocks == null
                ? null
                : this.randomEligibleBlocks.getMaterials().stream()
                .map(BlockRegenMaterial::getConfigurationString)
                .collect(Collectors.toList()));
        section.set("Depletion-Chain.Enabled", this.depletionChainEnabled);
        section.set("Depletion-Chain.Base-Block", this.depletionBaseBlock.name());
        section.set("Depletion-Chain.Worn-Block", this.depletionWornBlock.name());
        section.set("Depletion-Chain.Exhausted-Block", this.depletionExhaustedBlock.name());
        section.set("Depletion-Chain.Reset-Delay", this.depletionResetDelay);
    }

    @Override
    public String toString() {
        return "RegenerationRegion{" +
                "min=" + min +
                ", max=" + max +
                ", name='" + name + '\'' +
                ", presets=" + presets +
                ", all=" + all +
                ", priority=" + priority +
                ", respawnMode=" + respawnMode +
                ", randomAttempts=" + randomAttempts +
                ", randomAllowOrigin=" + randomAllowOrigin +
                ", depletionChainEnabled=" + depletionChainEnabled +
                ", depletionBaseBlock=" + depletionBaseBlock +
                ", depletionWornBlock=" + depletionWornBlock +
                ", depletionExhaustedBlock=" + depletionExhaustedBlock +
                ", depletionResetDelay=" + depletionResetDelay +
                '}';
    }
}
