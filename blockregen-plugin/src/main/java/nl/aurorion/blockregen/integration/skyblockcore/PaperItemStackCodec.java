package nl.aurorion.blockregen.integration.skyblockcore;

import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Base64;
import java.util.Objects;

/**
 * Lossless item persistence through Paper's {@code serializeAsBytes}; looked up reflectively because
 * BlockRegen compiles against the Spigot API.
 */
final class PaperItemStackCodec implements ItemStackCodec {

    private final Method serialize;
    private final Method deserialize;

    PaperItemStackCodec() {
        try {
            this.serialize = ItemStack.class.getMethod("serializeAsBytes");
            this.deserialize = ItemStack.class.getMethod("deserializeBytes", byte[].class);
            if (!Modifier.isStatic(deserialize.getModifiers())) {
                throw new NoSuchMethodException("ItemStack.deserializeBytes is not static");
            }
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Paper ItemStack byte serialization is required for safe pending rewards", exception);
        }
    }

    @Override
    public @NotNull String encode(@NotNull ItemStack itemStack) {
        Objects.requireNonNull(itemStack, "itemStack");
        try {
            byte[] bytes = (byte[]) serialize.invoke(itemStack.clone());
            return Base64.getEncoder().encodeToString(bytes);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not serialize a pending reward ItemStack", exception);
        }
    }

    @Override
    public @NotNull ItemStack decode(@NotNull String encoded) {
        Objects.requireNonNull(encoded, "encoded");
        try {
            byte[] bytes = Base64.getDecoder().decode(encoded);
            return ((ItemStack) deserialize.invoke(null, (Object) bytes)).clone();
        } catch (IllegalArgumentException | ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not deserialize a pending reward ItemStack", exception);
        }
    }
}
