package nl.aurorion.blockregen.integration.skyblockcore;

import org.bukkit.Location;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * A world-independent location that survives restarts and world unloads.
 */
public final class RewardLocation {

    private final UUID worldId;
    private final String worldName;
    private final double x;
    private final double y;
    private final double z;

    public RewardLocation(@Nullable UUID worldId, @NotNull String worldName, double x, double y, double z) {
        this.worldId = worldId;
        this.worldName = Objects.requireNonNull(worldName, "worldName");
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @NotNull
    public static RewardLocation capture(@NotNull Location location) {
        Objects.requireNonNull(location, "location");
        World world = location.getWorld();
        if (world == null) {
            throw new IllegalArgumentException("Reward location has no world");
        }
        return new RewardLocation(world.getUID(), world.getName(), location.getX(), location.getY(), location.getZ());
    }

    @Nullable
    public UUID getWorldId() {
        return worldId;
    }

    @NotNull
    public String getWorldName() {
        return worldName;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getZ() {
        return z;
    }

    @NotNull
    public Location in(@NotNull World world) {
        return new Location(world, x, y, z);
    }
}
