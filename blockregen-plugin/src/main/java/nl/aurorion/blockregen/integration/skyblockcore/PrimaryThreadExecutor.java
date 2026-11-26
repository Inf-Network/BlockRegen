package nl.aurorion.blockregen.integration.skyblockcore;

import org.jetbrains.annotations.NotNull;

public interface PrimaryThreadExecutor {

    boolean isPrimaryThread();

    /**
     * Runs the action now when already on the primary thread, otherwise schedules it there.
     */
    void execute(@NotNull Runnable action);
}
