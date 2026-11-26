package nl.aurorion.blockregen.integration.skyblockcore;

import net.infnetwork.skyblock.api.profile.SkyblockProfiles;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

/**
 * The only place that links against the Skyblock-Core profile API; loaded lazily by
 * {@link SkyblockCoreCharacterIds} once Skyblock-Core is known to be enabled.
 */
final class SkyblockCoreProfileLookup {

    private SkyblockCoreProfileLookup() {
    }

    @NotNull
    static UUID characterId(@NotNull Player player) {
        return SkyblockProfiles.characterId(player);
    }
}
