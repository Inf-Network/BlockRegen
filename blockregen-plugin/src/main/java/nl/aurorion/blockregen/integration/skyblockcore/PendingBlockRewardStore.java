package nl.aurorion.blockregen.integration.skyblockcore;

import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Crash-safe journal of reward batches whose delivery is not settled yet ({@code pending-stash-rewards.yml}).
 *
 * <p>Format 2 stores the account ({@code player}) and the receiving character ({@code character}) separately.
 * Format 1 files (written by 3.33.1-inf.3) only had {@code recipient}, the account id, which is read as both.
 */
final class PendingBlockRewardStore {

    static final String FILE_NAME = "pending-stash-rewards.yml";
    private static final int FORMAT_VERSION = 2;
    private static final int LEGACY_FORMAT_VERSION = 1;

    private final File file;
    private final ItemStackCodec itemCodec;
    private final Logger logger;

    PendingBlockRewardStore(@NotNull File dataFolder, @NotNull ItemStackCodec itemCodec, @NotNull Logger logger) {
        this.file = new File(Objects.requireNonNull(dataFolder, "dataFolder"), FILE_NAME);
        this.itemCodec = Objects.requireNonNull(itemCodec, "itemCodec");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    @NotNull
    List<PendingBlockReward> load() {
        List<PendingBlockReward> loaded = new ArrayList<>();
        if (!file.isFile()) {
            return loaded;
        }
        try {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            int version = yaml.getInt("version", -1);
            if (version != FORMAT_VERSION && version != LEGACY_FORMAT_VERSION) {
                throw new IllegalStateException("Unsupported pending reward format " + version);
            }
            for (Map<?, ?> raw : yaml.getMapList("operations")) {
                loaded.add(decodeOperation(raw, version));
            }
        } catch (RuntimeException exception) {
            // Keep the file untouched so the rewards can be recovered by hand.
            logger.log(Level.SEVERE, "Could not load pending Item Stash rewards; the recovery file was preserved.", exception);
            loaded.clear();
        }
        return loaded;
    }

    synchronized void save(@NotNull Collection<PendingBlockReward> operations) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("version", FORMAT_VERSION);
        List<Map<String, Object>> encoded = new ArrayList<>();
        for (PendingBlockReward operation : operations) {
            encoded.add(encodeOperation(operation));
        }
        yaml.set("operations", encoded);

        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            logger.severe("Could not create BlockRegen data folder for pending rewards.");
            return;
        }
        File temporary = new File(parent, file.getName() + ".tmp");
        try {
            yaml.save(temporary);
            try {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException exception) {
            logger.log(Level.SEVERE, "Could not save pending Item Stash rewards.", exception);
        }
    }

    private Map<String, Object> encodeOperation(PendingBlockReward pending) {
        BlockRewardDeliveryRequest request = pending.getRequest();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("operation-key", request.getOperationKey());
        data.put("player", request.getPlayerId().toString());
        data.put("character", request.getCharacterId().toString());
        data.put("state", pending.getState().name());
        encodeLocation(data, "block", request.getBlockDropLocation());
        encodeLocation(data, "overflow", request.getOverflowDropLocation());
        List<Map<String, Object>> rewards = new ArrayList<>();
        for (BlockRewardItem reward : request.getRewards()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("item", itemCodec.encode(reward.getItemStack()));
            item.put("drop-naturally", reward.isDropNaturally());
            rewards.add(item);
        }
        data.put("rewards", rewards);
        return data;
    }

    private PendingBlockReward decodeOperation(Map<?, ?> data, int version) {
        RewardOperationId operationId = RewardOperationId.fromKey(string(data, "operation-key"));
        UUID player;
        UUID character;
        if (version == LEGACY_FORMAT_VERSION) {
            player = UUID.fromString(string(data, "recipient"));
            character = player;
        } else {
            player = UUID.fromString(string(data, "player"));
            character = UUID.fromString(string(data, "character"));
        }
        PendingBlockReward.State state = PendingBlockReward.State.valueOf(string(data, "state"));
        RewardLocation block = decodeLocation(data, "block");
        RewardLocation overflow = decodeLocation(data, "overflow");

        Object rawRewards = data.get("rewards");
        if (!(rawRewards instanceof List)) {
            throw new IllegalArgumentException("Pending reward has no item list");
        }
        List<BlockRewardItem> rewards = new ArrayList<>();
        for (Object raw : (List<?>) rawRewards) {
            if (!(raw instanceof Map)) {
                throw new IllegalArgumentException("Invalid pending reward item");
            }
            Map<?, ?> item = (Map<?, ?>) raw;
            rewards.add(new BlockRewardItem(itemCodec.decode(string(item, "item")),
                    Boolean.parseBoolean(String.valueOf(item.get("drop-naturally")))));
        }
        return new PendingBlockReward(
                BlockRewardDeliveryRequest.restore(operationId, player, character, block, overflow, rewards), state);
    }

    private static void encodeLocation(Map<String, Object> target, String prefix, RewardLocation location) {
        target.put(prefix + "-world-id", location.getWorldId() == null ? "" : location.getWorldId().toString());
        target.put(prefix + "-world", location.getWorldName());
        target.put(prefix + "-x", location.getX());
        target.put(prefix + "-y", location.getY());
        target.put(prefix + "-z", location.getZ());
    }

    private static RewardLocation decodeLocation(Map<?, ?> source, String prefix) {
        String worldId = string(source, prefix + "-world-id");
        return new RewardLocation(worldId.isEmpty() ? null : UUID.fromString(worldId),
                string(source, prefix + "-world"),
                number(source, prefix + "-x"),
                number(source, prefix + "-y"),
                number(source, prefix + "-z"));
    }

    private static String string(Map<?, ?> source, String key) {
        Object value = source.get(key);
        if (value == null) {
            throw new IllegalArgumentException("Missing pending reward field " + key);
        }
        return String.valueOf(value);
    }

    private static double number(Map<?, ?> source, String key) {
        Object value = source.get(key);
        if (!(value instanceof Number)) {
            throw new IllegalArgumentException("Invalid pending reward number " + key);
        }
        return ((Number) value).doubleValue();
    }
}
