package nl.aurorion.blockregen.region.struct;

import com.cryptomorin.xseries.XMaterial;
import lombok.Getter;
import lombok.Setter;
import nl.aurorion.blockregen.preset.material.TargetMaterial;
import nl.aurorion.blockregen.util.Locations;
import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class RawRegion {

    @Getter
    private final String name;
    @Getter
    private final String min;
    @Getter
    private final String max;

    @Getter
    private final List<String> blockPresets;

    @Getter
    private final boolean all;

    @Getter
    private final int priority;

    @Getter
    private final Boolean disableOtherBreak;

    @Getter
    private final RespawnMode respawnMode;

    @Getter
    @Nullable
    private final TargetMaterial randomEligibleBlocks;

    @Getter
    private final int randomAttempts;

    @Getter
    private final boolean randomAllowOrigin;

    @Getter
    private final boolean depletionChainEnabled;

    @Getter
    private final XMaterial depletionBaseBlock;

    @Getter
    private final XMaterial depletionWornBlock;

    @Getter
    private final XMaterial depletionExhaustedBlock;

    @Getter
    private final int depletionResetDelay;

    @Getter
    @Setter
    private boolean reattempt = false;

    public RawRegion(String name, String min, String max, List<String> blockPresets, boolean all, int priority, Boolean disableOtherBreak) {
        this(name, min, max, blockPresets, all, priority, disableOtherBreak, RespawnMode.FIXED, null,
                RegenerationRegion.DEFAULT_RANDOM_ATTEMPTS, false, false, XMaterial.STONE,
                XMaterial.COBBLESTONE, XMaterial.BEDROCK, RegenerationRegion.DEFAULT_DEPLETION_RESET_DELAY);
    }

    public RawRegion(String name, String min, String max, List<String> blockPresets, boolean all, int priority,
                     Boolean disableOtherBreak, RespawnMode respawnMode,
                     @Nullable TargetMaterial randomEligibleBlocks, int randomAttempts, boolean randomAllowOrigin) {
        this(name, min, max, blockPresets, all, priority, disableOtherBreak, respawnMode, randomEligibleBlocks,
                randomAttempts, randomAllowOrigin, false, XMaterial.STONE, XMaterial.COBBLESTONE,
                XMaterial.BEDROCK, RegenerationRegion.DEFAULT_DEPLETION_RESET_DELAY);
    }

    public RawRegion(String name, String min, String max, List<String> blockPresets, boolean all, int priority,
                     Boolean disableOtherBreak, RespawnMode respawnMode,
                     @Nullable TargetMaterial randomEligibleBlocks, int randomAttempts, boolean randomAllowOrigin,
                     boolean depletionChainEnabled, XMaterial depletionBaseBlock, XMaterial depletionWornBlock,
                     XMaterial depletionExhaustedBlock, int depletionResetDelay) {
        this.name = name;
        this.min = min;
        this.max = max;
        this.blockPresets = blockPresets;
        this.all = all;
        this.priority = priority;
        this.disableOtherBreak = disableOtherBreak;
        this.respawnMode = respawnMode;
        this.randomEligibleBlocks = randomEligibleBlocks;
        this.randomAttempts = randomAttempts;
        this.randomAllowOrigin = randomAllowOrigin;
        this.depletionChainEnabled = depletionChainEnabled;
        this.depletionBaseBlock = depletionBaseBlock;
        this.depletionWornBlock = depletionWornBlock;
        this.depletionExhaustedBlock = depletionExhaustedBlock;
        this.depletionResetDelay = depletionResetDelay;
    }

    public RegenerationRegion build() {
        Location min = Locations.locationFromString(this.min);
        Location max = Locations.locationFromString(this.max);

        if (min == null || max == null) {
            return null;
        }

        Location actualMin = new Location(min.getWorld(), Double.min(min.getX(), max.getX()), Double.min(min.getY(), max.getY()), Double.min(min.getZ(), max.getZ()));
        Location actualMax = new Location(min.getWorld(), Double.max(min.getX(), max.getX()), Double.max(min.getY(), max.getY()), Double.max(min.getZ(), max.getZ()));

        RegenerationRegion region = new RegenerationRegion(name, actualMin, actualMax);
        region.setDisableOtherBreak(disableOtherBreak);
        region.setPriority(priority);
        region.setAll(all);
        region.setRespawnMode(respawnMode);
        region.setRandomEligibleBlocks(randomEligibleBlocks);
        region.setRandomAttempts(randomAttempts);
        region.setRandomAllowOrigin(randomAllowOrigin);
        region.setDepletionChainEnabled(depletionChainEnabled);
        region.setDepletionBaseBlock(depletionBaseBlock);
        region.setDepletionWornBlock(depletionWornBlock);
        region.setDepletionExhaustedBlock(depletionExhaustedBlock);
        region.setDepletionResetDelay(depletionResetDelay);
        return region;
    }
}
