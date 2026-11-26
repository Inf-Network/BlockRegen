package nl.aurorion.blockregen.integration.skyblockcore;

import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Idempotency key of one reward batch, {@code blockregen:<uuid>}.
 */
public final class RewardOperationId {

    public static final String PREFIX = "blockregen:";

    private final UUID value;

    private RewardOperationId(@NotNull UUID value) {
        this.value = Objects.requireNonNull(value, "value");
    }

    @NotNull
    public static RewardOperationId create() {
        return new RewardOperationId(UUID.randomUUID());
    }

    @NotNull
    public static RewardOperationId fromUuid(@NotNull UUID value) {
        return new RewardOperationId(value);
    }

    @NotNull
    public static RewardOperationId fromKey(@NotNull String operationKey) {
        Objects.requireNonNull(operationKey, "operationKey");
        if (!operationKey.startsWith(PREFIX)) {
            throw new IllegalArgumentException("Invalid BlockRegen operation key: " + operationKey);
        }
        return fromUuid(UUID.fromString(operationKey.substring(PREFIX.length())));
    }

    @NotNull
    public UUID getValue() {
        return value;
    }

    @NotNull
    public String asKey() {
        return PREFIX + value;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof RewardOperationId && value.equals(((RewardOperationId) other).value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }

    @Override
    public String toString() {
        return asKey();
    }
}
