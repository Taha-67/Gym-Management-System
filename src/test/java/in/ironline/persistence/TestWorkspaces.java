package in.ironline.persistence;

import java.io.IOException;
import java.nio.file.Path;

/** Configures portable passphrase protection in Live workspace tests when Windows DPAPI is unavailable (macOS/Linux CI). */
public final class TestWorkspaces {
    private static final char[] CI_TEST_PASSPHRASE = "GymStack-CI-Test-Passphrase!2026".toCharArray();

    private TestWorkspaces() {}

    public static FileGymStore live(Path dir) throws IOException {
        FileGymStore store = new FileGymStore(dir, false);
        ensureUnlocked(store);
        return store;
    }

    public static void ensureUnlocked(FileGymStore store) throws IOException {
        if (store.isDemo() || store.isKeyUnlocked()) return;
        switch (store.keyUnlockRequirement()) {
            case INITIAL_PASSPHRASE_SETUP -> store.setupLiveWithPassphrase(CI_TEST_PASSPHRASE.clone());
            case PASSPHRASE_REQUIRED -> store.unlockWithPassphrase(CI_TEST_PASSPHRASE.clone());
            default -> {
                // DPAPI or explicit error paths are handled by the caller/test directly.
            }
        }
    }
}
