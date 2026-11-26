package nl.aurorion.blockregen.integration.skyblockcore;

import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

/**
 * Resolves the Skyblock-Core character (profile) a player is currently playing.
 */
interface CharacterIdResolver {

    @NotNull
    UUID characterId(@NotNull Player player);
}
