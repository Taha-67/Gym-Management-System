package in.ironline.persistence;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;

/** Authenticated AES-256-GCM envelope storing database encryption keys protected by DPAPI, passphrase, and recovery key. */
public final class KeyEnvelope {
    public enum ProtectionMode {
        DPAPI_WITH_RECOVERY,
        PASSPHRASE_WITH_RECOVERY
    }

    private static final int FORMAT_VERSION = 1;
    private static final int DEK_BYTES = 32;
    private static final int SALT_BYTES = 16;
    private static final int IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    public static final int PBKDF2_ITERATIONS = 600_000;
    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final SecureRandom RANDOM = new SecureRandom();

    private record WrappedSlot(byte[] salt, int iterations, byte[] iv, byte[] ciphertext) {}

    private final String workspaceKind;
    private final ProtectionMode mode;
    private final byte[] dpapiWrappedDek;
    private final WrappedSlot passphraseSlot;
    private final WrappedSlot recoverySlot;

    private KeyEnvelope(String workspaceKind, ProtectionMode mode, byte[] dpapiWrappedDek,
                        WrappedSlot passphraseSlot, WrappedSlot recoverySlot) {
        if (!"live".equals(workspaceKind) && !"demo".equals(workspaceKind)) {
            throw new IllegalArgumentException("Invalid workspace kind.");
        }
        this.workspaceKind = workspaceKind;
        this.mode = Objects.requireNonNull(mode, "mode");
        if (mode == ProtectionMode.DPAPI_WITH_RECOVERY) {
            if (dpapiWrappedDek == null || dpapiWrappedDek.length == 0 || passphraseSlot != null) {
                throw new IllegalArgumentException("DPAPI mode requires a DPAPI slot without a passphrase slot.");
            }
        } else if (mode == ProtectionMode.PASSPHRASE_WITH_RECOVERY) {
            if (passphraseSlot == null || dpapiWrappedDek != null) {
                throw new IllegalArgumentException("Passphrase mode prohibits an automatic DPAPI bypass slot.");
            }
        }
        this.dpapiWrappedDek = dpapiWrappedDek == null ? null : dpapiWrappedDek.clone();
        this.passphraseSlot = passphraseSlot;
        this.recoverySlot = Objects.requireNonNull(recoverySlot, "recoverySlot");
    }

    public ProtectionMode mode() { return mode; }
    public String workspaceKind() { return workspaceKind; }
    public boolean requiresPassphrase() { return mode == ProtectionMode.PASSPHRASE_WITH_RECOVERY; }

    public static byte[] generateDek() {
        byte[] dek = new byte[DEK_BYTES];
        RANDOM.nextBytes(dek);
        return dek;
    }

    /** Generates a 160-bit cryptographic recovery key formatted in 8 readable Base32 groups. */
    public static String generateRecoveryKey() {
        byte[] raw = new byte[20];
        RANDOM.nextBytes(raw);
        try {
            StringBuilder encoded = new StringBuilder(39);
            int buffer = 0;
            int bitsLeft = 0;
            int emitted = 0;
            for (byte b : raw) {
                buffer = (buffer << 8) | (b & 0xFF);
                bitsLeft += 8;
                while (bitsLeft >= 5) {
                    if (emitted > 0 && emitted % 4 == 0) encoded.append('-');
                    int index = (buffer >> (bitsLeft - 5)) & 0x1F;
                    encoded.append(BASE32_ALPHABET.charAt(index));
                    bitsLeft -= 5;
                    emitted++;
                }
            }
            return encoded.toString();
        } finally {
            Arrays.fill(raw, (byte) 0);
        }
    }

    public static KeyEnvelope createWithDpapiAndRecovery(String workspaceKind, byte[] dek, char[] recoveryKey)
            throws IOException {
        requireDek(dek);
        char[] normalizedRecovery = normalizeRecoveryKey(recoveryKey);
        try {
            byte[] dpapi = WindowsDataProtection.protect(dek, "GymStack " + workspaceKind + " database key");
            WrappedSlot recovery = wrapSecret(workspaceKind, ProtectionMode.DPAPI_WITH_RECOVERY, "recovery", dek, normalizedRecovery);
            return new KeyEnvelope(workspaceKind, ProtectionMode.DPAPI_WITH_RECOVERY, dpapi, null, recovery);
        } finally {
            Arrays.fill(normalizedRecovery, '\0');
        }
    }

    public static KeyEnvelope createWithPassphraseAndRecovery(String workspaceKind, byte[] dek,
                                                              char[] passphrase, char[] recoveryKey)
            throws IOException {
        requireDek(dek);
        requirePassphrase(passphrase);
        char[] normalizedRecovery = normalizeRecoveryKey(recoveryKey);
        try {
            WrappedSlot pass = wrapSecret(workspaceKind, ProtectionMode.PASSPHRASE_WITH_RECOVERY, "passphrase", dek, passphrase);
            WrappedSlot recovery = wrapSecret(workspaceKind, ProtectionMode.PASSPHRASE_WITH_RECOVERY, "recovery", dek, normalizedRecovery);
            return new KeyEnvelope(workspaceKind, ProtectionMode.PASSPHRASE_WITH_RECOVERY, null, pass, recovery);
        } finally {
            Arrays.fill(normalizedRecovery, '\0');
        }
    }

    public KeyEnvelope withPassphrase(byte[] verifiedDek, char[] newPassphrase, char[] recoveryKey) throws IOException {
        return createWithPassphraseAndRecovery(workspaceKind, verifiedDek, newPassphrase, recoveryKey);
    }

    public KeyEnvelope withDpapi(byte[] verifiedDek, char[] recoveryKey) throws IOException {
        return createWithDpapiAndRecovery(workspaceKind, verifiedDek, recoveryKey);
    }

    public byte[] unwrapWithDpapi() throws IOException {
        if (mode != ProtectionMode.DPAPI_WITH_RECOVERY || dpapiWrappedDek == null) {
            throw new IOException("Workspace passphrase protection is enabled; unlock requires the passphrase.");
        }
        byte[] dek = WindowsDataProtection.unprotect(dpapiWrappedDek);
        if (dek.length != DEK_BYTES) {
            Arrays.fill(dek, (byte) 0);
            throw new IOException("Recovered key has an unexpected length.");
        }
        return dek;
    }

    public byte[] unwrapWithPassphrase(char[] passphrase) throws IOException {
        if (mode != ProtectionMode.PASSPHRASE_WITH_RECOVERY || passphraseSlot == null) {
            throw new IOException("This workspace does not use a workspace passphrase.");
        }
        if (passphrase == null || passphrase.length == 0 || passphrase.length > 256) {
            throw new IOException("Enter the workspace passphrase.");
        }
        return unwrapSlot(workspaceKind, mode, "passphrase", passphraseSlot, passphrase);
    }

    public byte[] unwrapWithRecoveryKey(char[] recoveryKey) throws IOException {
        char[] normalized = normalizeRecoveryKey(recoveryKey);
        try {
            return unwrapSlot(workspaceKind, mode, "recovery", recoverySlot, normalized);
        } finally {
            Arrays.fill(normalized, '\0');
        }
    }

    public void save(Path file) throws IOException {
        Objects.requireNonNull(file, "file");
        Files.createDirectories(file.getParent());
        SqliteDatabase.restrictOwnerOnly(file.getParent());
        Properties props = new Properties();
        props.setProperty("version", Integer.toString(FORMAT_VERSION));
        props.setProperty("workspace", workspaceKind);
        props.setProperty("mode", mode.name());
        if (dpapiWrappedDek != null) {
            props.setProperty("dpapi.blob", b64(dpapiWrappedDek));
        }
        if (passphraseSlot != null) writeSlot(props, "passphrase", passphraseSlot);
        writeSlot(props, "recovery", recoverySlot);

        StringWriter writer = new StringWriter();
        props.store(writer, "GymStack Key Envelope");
        Path staged = Files.createTempFile(file.getParent(), "keyenv-", ".tmp");
        try {
            Files.writeString(staged, writer.toString(), StandardCharsets.UTF_8);
            Files.move(staged, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            SqliteDatabase.restrictOwnerOnly(file);
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    public static KeyEnvelope load(Path file, String expectedWorkspaceKind) throws IOException {
        Objects.requireNonNull(file, "file");
        if (!Files.isRegularFile(file)) {
            throw new IOException("Key envelope file is missing.");
        }
        Properties props = new Properties();
        props.load(new StringReader(Files.readString(file, StandardCharsets.UTF_8)));
        int version;
        try {
            version = Integer.parseInt(props.getProperty("version", "0"));
        } catch (NumberFormatException bad) {
            throw new IOException("Key envelope version is invalid.");
        }
        if (version != FORMAT_VERSION) {
            throw new IOException("Unsupported key envelope version: " + version);
        }
        String workspace = props.getProperty("workspace", "");
        if (expectedWorkspaceKind != null && !expectedWorkspaceKind.equals(workspace)) {
            throw new IOException("Key envelope belongs to a different workspace.");
        }
        ProtectionMode mode;
        try {
            mode = ProtectionMode.valueOf(props.getProperty("mode", ""));
        } catch (IllegalArgumentException bad) {
            throw new IOException("Key envelope protection mode is invalid.");
        }
        byte[] dpapi = props.containsKey("dpapi.blob") ? decode(props.getProperty("dpapi.blob")) : null;
        WrappedSlot pass = props.containsKey("passphrase.ct") ? readSlot(props, "passphrase") : null;
        WrappedSlot rec = readSlot(props, "recovery");
        try {
            return new KeyEnvelope(workspace, mode, dpapi, pass, rec);
        } catch (IllegalArgumentException invalid) {
            throw new IOException(invalid.getMessage(), invalid);
        }
    }

    private static WrappedSlot wrapSecret(String workspaceKind, ProtectionMode mode, String slotName,
                                          byte[] dek, char[] secret) throws IOException {
        byte[] salt = new byte[SALT_BYTES];
        byte[] iv = new byte[IV_BYTES];
        RANDOM.nextBytes(salt);
        RANDOM.nextBytes(iv);
        byte[] kek = deriveKek(secret, salt, PBKDF2_ITERATIONS);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(kek, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            cipher.updateAAD(aad(workspaceKind, mode, slotName));
            byte[] ciphertext = cipher.doFinal(dek);
            return new WrappedSlot(salt, PBKDF2_ITERATIONS, iv, ciphertext);
        } catch (GeneralSecurityException failure) {
            throw new IOException("Could not wrap database encryption key.", failure);
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
    }

    private static byte[] unwrapSlot(String workspaceKind, ProtectionMode mode, String slotName,
                                     WrappedSlot slot, char[] secret) throws IOException {
        byte[] kek = deriveKek(secret, slot.salt(), slot.iterations());
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(kek, "AES"), new GCMParameterSpec(GCM_TAG_BITS, slot.iv()));
            cipher.updateAAD(aad(workspaceKind, mode, slotName));
            byte[] dek = cipher.doFinal(slot.ciphertext());
            if (dek.length != DEK_BYTES) {
                Arrays.fill(dek, (byte) 0);
                throw new IOException("Unwrapped key has invalid length.");
            }
            return dek;
        } catch (GeneralSecurityException failure) {
            throw new IOException("Could not unlock database key with the provided credential.", failure);
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
    }

    private static byte[] deriveKek(char[] secret, byte[] salt, int iterations) throws IOException {
        if (iterations < 600_000 || iterations > 2_000_000) {
            throw new IOException("Unsupported key derivation work factor.");
        }
        var spec = new PBEKeySpec(secret, salt, iterations, DEK_BYTES * 8);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException failure) {
            throw new IOException("PBKDF2 key derivation is unavailable.", failure);
        } finally {
            spec.clearPassword();
        }
    }

    private static byte[] aad(String workspaceKind, ProtectionMode mode, String slotName) {
        return ("gymstack-key-envelope:v" + FORMAT_VERSION + ":" + workspaceKind + ":" + mode.name() + ":" + slotName)
                .getBytes(StandardCharsets.UTF_8);
    }

    private static void requireDek(byte[] dek) throws IOException {
        if (dek == null || dek.length != DEK_BYTES) {
            throw new IOException("Database key must be 256 bits.");
        }
    }

    private static void requirePassphrase(char[] passphrase) throws IOException {
        if (passphrase == null || passphrase.length < 12 || passphrase.length > 256) {
            throw new IOException("Choose a workspace passphrase with 12–256 characters.");
        }
    }

    static char[] normalizeRecoveryKey(char[] raw) throws IOException {
        if (raw == null || raw.length == 0) throw new IOException("Enter a valid recovery key.");
        StringBuilder compact = new StringBuilder(32);
        for (char c : raw) {
            if (c == '-' || Character.isWhitespace(c)) continue;
            char upper = Character.toUpperCase(c);
            if (BASE32_ALPHABET.indexOf(upper) < 0) {
                throw new IOException("Recovery key contains invalid characters.");
            }
            compact.append(upper);
        }
        if (compact.length() != 32) {
            throw new IOException("Recovery key must contain 32 Base32 characters.");
        }
        char[] chars = new char[compact.length()];
        compact.getChars(0, compact.length(), chars, 0);
        compact.setLength(0);
        return chars;
    }

    private static void writeSlot(Properties props, String prefix, WrappedSlot slot) {
        props.setProperty(prefix + ".salt", b64(slot.salt()));
        props.setProperty(prefix + ".iter", Integer.toString(slot.iterations()));
        props.setProperty(prefix + ".iv", b64(slot.iv()));
        props.setProperty(prefix + ".ct", b64(slot.ciphertext()));
    }

    private static WrappedSlot readSlot(Properties props, String prefix) throws IOException {
        if (!props.containsKey(prefix + ".salt") || !props.containsKey(prefix + ".iv")
                || !props.containsKey(prefix + ".ct")) {
            throw new IOException("Key envelope is missing " + prefix + " slot fields.");
        }
        int iterations;
        try {
            iterations = Integer.parseInt(props.getProperty(prefix + ".iter", "0"));
        } catch (NumberFormatException bad) {
            throw new IOException("Key envelope work factor is invalid.");
        }
        return new WrappedSlot(
                decode(props.getProperty(prefix + ".salt")),
                iterations,
                decode(props.getProperty(prefix + ".iv")),
                decode(props.getProperty(prefix + ".ct"))
        );
    }

    private static String b64(byte[] bytes) { return Base64.getEncoder().encodeToString(bytes); }

    private static byte[] decode(String encoded) throws IOException {
        try {
            return Base64.getDecoder().decode(encoded.strip());
        } catch (IllegalArgumentException bad) {
            throw new IOException("Key envelope payload is malformed.", bad);
        }
    }
}
