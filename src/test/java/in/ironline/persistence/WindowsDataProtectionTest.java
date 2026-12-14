package in.ironline.persistence;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclFileAttributeView;
import java.security.SecureRandom;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class WindowsDataProtectionTest {
    @TempDir Path temp;

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void dpapiProtectsAndUnprotectsSecretBytesAndRejectsTampering() throws Exception {
        assertTrue(WindowsDataProtection.isWindows());
        assertTrue(WindowsDataProtection.isDpapiAvailable());

        byte[] dek = new byte[32];
        new SecureRandom().nextBytes(dek);
        byte[] encrypted = WindowsDataProtection.protect(dek, "GymStack test key");
        assertNotNull(encrypted);
        assertTrue(encrypted.length > dek.length);
        assertFalse(Arrays.equals(dek, encrypted));

        byte[] recovered = WindowsDataProtection.unprotect(encrypted);
        assertArrayEquals(dek, recovered);

        // Tampering with DPAPI ciphertext must fail cleanly rather than falling back.
        byte[] corrupted = encrypted.clone();
        corrupted[corrupted.length - 1] ^= (byte) 0x5A;
        assertThrows(IOException.class, () -> WindowsDataProtection.unprotect(corrupted));
        assertThrows(IOException.class, () -> WindowsDataProtection.unprotect(new byte[0]));
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void ntfsOwnerAclRestrictsDirectoryAndDatabaseFileToSingleOwner() throws Exception {
        Path folder = temp.resolve("protected-dir");
        Files.createDirectories(folder);
        Path secret = folder.resolve("gym.db");
        Files.writeString(secret, "sensitive payload", StandardCharsets.UTF_8);

        SqliteDatabase.restrictOwnerOnly(folder);
        SqliteDatabase.restrictOwnerOnly(secret);

        AclFileAttributeView dirAcl = Files.getFileAttributeView(folder, AclFileAttributeView.class);
        AclFileAttributeView fileAcl = Files.getFileAttributeView(secret, AclFileAttributeView.class);
        if (dirAcl != null && fileAcl != null) {
            assertEquals(1, dirAcl.getAcl().size(), "Directory DACL should allow only the owning account");
            assertEquals(dirAcl.getOwner(), dirAcl.getAcl().getFirst().principal());
            assertEquals(1, fileAcl.getAcl().size(), "File DACL should allow only the owning account");
            assertEquals(fileAcl.getOwner(), fileAcl.getAcl().getFirst().principal());
        }
    }

    @Test
    void nonWindowsBehaviorIsSafelyGuarded() {
        if (WindowsDataProtection.isWindows()) return;
        assertFalse(WindowsDataProtection.isDpapiAvailable());
        assertThrows(UnsupportedOperationException.class,
                () -> WindowsDataProtection.protect(new byte[16], "test"));
        assertThrows(UnsupportedOperationException.class,
                () -> WindowsDataProtection.unprotect(new byte[16]));
    }
}
