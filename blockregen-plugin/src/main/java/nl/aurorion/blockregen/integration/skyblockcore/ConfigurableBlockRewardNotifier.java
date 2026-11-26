package nl.aurorion.blockregen.integration.skyblockcore;

import nl.aurorion.blockregen.util.Colors;
import nl.aurorion.blockregen.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Sends the configured stash / fallback messages, rate limited per player so mining streaks don't spam chat.
 */
final class ConfigurableBlockRewardNotifier implements BlockRewardNotifier {

    private static final long STASHED_COOLDOWN_MILLIS = 5_000L;
    private static final long FALLBACK_COOLDOWN_MILLIS = 30_000L;

    private final Map<UUID, Long> lastStashed = new HashMap<>();
    private final Map<UUID, Long> lastFallback = new HashMap<>();

    @Override
    public void stashed(@NotNull BlockRewardDeliveryRequest request, long amount, @NotNull SkyblockCoreStashSettings settings) {
        if (!settings.isNotifyStashed() || amount <= 0 || !canSend(lastStashed, request.getPlayerId(), STASHED_COOLDOWN_MILLIS)) {
            return;
        }
        Player player = Bukkit.getPlayer(request.getPlayerId());
        if (player != null && player.isOnline()) {
            send(player, Text.replace(settings.getStashedMessage(), "amount", amount));
        }
    }

    @Override
    public void fallback(@NotNull BlockRewardDeliveryRequest request, @NotNull SkyblockCoreStashSettings settings) {
        if (!canSend(lastFallback, request.getPlayerId(), FALLBACK_COOLDOWN_MILLIS)) {
            return;
        }
        Player player = Bukkit.getPlayer(request.getPlayerId());
        if (player != null && player.isOnline()) {
            send(player, settings.getFallbackMessage());
        }
    }

    private void send(Player player, String raw) {
        if (raw != null && !raw.isEmpty()) {
            player.sendMessage(Colors.color(Text.parse(raw, player)));
        }
    }

    private boolean canSend(Map<UUID, Long> timestamps, UUID player, long cooldown) {
        long now = System.currentTimeMillis();
        Long previous = timestamps.get(player);
        if (previous != null && now - previous < cooldown) {
            return false;
        }
        timestamps.put(player, now);
        return true;
    }
}
