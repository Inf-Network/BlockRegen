package nl.aurorion.blockregen.region.struct;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Controls where a completed regeneration process places its resulting block.
 */
public enum RespawnMode {
    /** Regenerate at the block that was originally broken. */
    FIXED,
    /** Regenerate at a random eligible block inside the same bounded region. */
    RANDOM;

    @NotNull
    public static RespawnMode parse(@Nullable String input) {
        if (input == null || input.trim().isEmpty()) {
            return FIXED;
        }

        return valueOf(input.trim().replace('-', '_').toUpperCase(Locale.ROOT));
    }
}
