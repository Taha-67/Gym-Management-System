package in.ironline.persistence;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class KeyEnvelopeTest {
    @TempDir Path temp;

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void dpapiAndRecoveryKeyWrapUnwrapAndTransitionToPassphrasePreventsDpapiBypass() throws Exception {
        byte[] dek = KeyEnvelope.generateDek();
        assertEquals(32, dek.length);
        char[] recoveryKey = KeyEnvelope.generateRecoveryKey().toCharArray();
        assertEquals(39, recoveryKey.length); // 8 x 4 chars + 7 hyphens

        Path envelopeFile = temp.resolve("live-key.enc");
        KeyEnvelope env = KeyEnvelope.createWithDpapiAndRecovery("live", dek, recoveryKey);
        env.save(envelopeFile);

        KeyEnvelope loaded = KeyEnvelope.load(envelopeFile, "live");
        assertArrayEquals(dek, loaded.unwrapWithDpapi());
        // Recovery key must unwrap independently of DPAPI (e.g., on a new PC) and tolerate lowercase/spaces.
        String messyRecovery = "  " + new String(recoveryKey).toLowerCase() + "  ";
        assertArrayEquals(dek, loaded.unwrapWithRecoveryKey(messyRecovery.toCharArray()));
        assertThrows(IOException.class, () -> loaded.unwrapWithRecoveryKey(
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA".toCharArray()));
        assertThrows(IOException.class, () -> KeyEnvelope.load(envelopeFile, "demo"));

        // Switching to optional passphrase protection MUST eliminate DPAPI auto-unlock bypass.
        char[] passphrase = "strong-gym-vault-passphrase".toCharArray();
        KeyEnvelope passphraseEnv = loaded.withPassphrase(dek, passphrase, recoveryKey);
        passphraseEnv.save(envelopeFile);

        KeyEnvelope reloadedPass = KeyEnvelope.load(envelopeFile, "live");
        assertTrue(reloadedPass.requiresPassphrase());
        assertThrows(IOException.class, reloadedPass::unwrapWithDpapi);
        assertArrayEquals(dek, reloadedPass.unwrapWithPassphrase(passphrase));
        assertArrayEquals(dek, reloadedPass.unwrapWithRecoveryKey(recoveryKey));
        assertThrows(IOException.class, () -> reloadedPass.unwrapWithPassphrase("wrong-passphrase-123".toCharArray()));

        // Verify raw file does not expose DEK or passphrase in plaintext.
        String raw = Files.readString(envelopeFile, StandardCharsets.UTF_8);
        assertFalse(raw.contains("dpapi.blob"));
        assertFalse(raw.contains("strong-gym-vault-passphrase"));
        Arrays.fill(passphrase, '\0');
        Arrays.fill(recoveryKey, '\0');
    }

    @Test
    void passphraseAndRecoveryWorkCrossPlatformAndRejectTamperedEnvelopeOrAadMismatch() throws Exception {
        byte[] dek = KeyEnvelope.generateDek();
        char[] passphrase = "portable-unix-passphrase".toCharArray();
        char[] recoveryKey = KeyEnvelope.generateRecoveryKey().toCharArray();
        Path file = temp.resolve("portable.enc");
        KeyEnvelope.createWithPassphraseAndRecovery("live", dek, passphrase, recoveryKey).save(file);

        KeyEnvelope loaded = KeyEnvelope.load(file, "live");
        assertArrayEquals(dek, loaded.unwrapWithPassphrase(passphrase));
        assertArrayEquals(dek, loaded.unwrapWithRecoveryKey(recoveryKey));

        // Tamper workspace header -> AAD mismatch or workspace mismatch must fail authentication.
        String content = Files.readString(file, StandardCharsets.UTF_8);
        Path forgedWorkspace = temp.resolve("forged.enc");
        Files.writeString(forgedWorkspace, content.replace("workspace=live", "workspace=demo"), StandardCharsets.UTF_8);
        KeyEnvelope forged = KeyEnvelope.load(forgedWorkspace, "demo");
        assertThrows(IOException.class, () -> forged.unwrapWithPassphrase(passphrase));

        // Reject injected DPAPI bypass slot when mode is PASSPHRASE_WITH_RECOVERY.
        Path injected = temp.resolve("injected.enc");
        Files.writeString(injected, content + "\ndpapi.blob=AAAA\n", StandardCharsets.UTF_8);
        assertThrows(IOException.class, () -> KeyEnvelope.load(injected, "live"));

        Arrays.fill(passphrase, '\0');
        Arrays.fill(recoveryKey, '\0');
    }
}
