package in.ironline.persistence;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryFlag;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.UserPrincipal;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Windows-native DPAPI (CurrentUser) protection and NTFS owner-only ACL enforcement. */
public final class WindowsDataProtection {
    private static final int CRYPTPROTECT_UI_FORBIDDEN = 0x1;

    private WindowsDataProtection() {}

    public static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    public static boolean isDpapiAvailable() {
        if (!isWindows()) return false;
        try {
            return Crypt32.INSTANCE != null && Kernel32.INSTANCE != null;
        } catch (LinkageError unavailable) {
            return false;
        }
    }

    /** Encrypts secret bytes bound strictly to the current Windows user account via DPAPI. */
    public static byte[] protect(byte[] plaintext, String description) throws IOException {
        Objects.requireNonNull(plaintext, "plaintext");
        if (!isWindows()) {
            throw new UnsupportedOperationException("Windows DPAPI is available only on Windows.");
        }
        DATA_BLOB inBlob = new DATA_BLOB();
        DATA_BLOB outBlob = new DATA_BLOB();
        Memory inputMem = allocateBlobMemory(plaintext);
        try {
            inBlob.cbData = plaintext.length;
            inBlob.pbData = inputMem;
            WString desc = description == null ? null : new WString(description);
            boolean ok = Crypt32.INSTANCE.CryptProtectData(
                    inBlob, desc, null, null, null, CRYPTPROTECT_UI_FORBIDDEN, outBlob);
            if (!ok || outBlob.pbData == null || outBlob.cbData <= 0) {
                throw new IOException("Windows DPAPI protection failed (error " + Native.getLastError() + ").");
            }
            return outBlob.pbData.getByteArray(0, outBlob.cbData);
        } catch (LinkageError failure) {
            throw new IOException("Windows DPAPI native library is unavailable.", failure);
        } finally {
            if (inputMem != null) inputMem.clear();
            if (outBlob.pbData != null) Kernel32.INSTANCE.LocalFree(outBlob.pbData);
        }
    }

    /** Decrypts bytes previously protected by the same Windows user account via DPAPI. */
    public static byte[] unprotect(byte[] ciphertext) throws IOException {
        Objects.requireNonNull(ciphertext, "ciphertext");
        if (ciphertext.length == 0) throw new IOException("Protected key payload is empty.");
        if (!isWindows()) {
            throw new UnsupportedOperationException("Windows DPAPI is available only on Windows.");
        }
        DATA_BLOB inBlob = new DATA_BLOB();
        DATA_BLOB outBlob = new DATA_BLOB();
        Memory inputMem = allocateBlobMemory(ciphertext);
        try {
            inBlob.cbData = ciphertext.length;
            inBlob.pbData = inputMem;
            boolean ok = Crypt32.INSTANCE.CryptUnprotectData(
                    inBlob, null, null, null, null, CRYPTPROTECT_UI_FORBIDDEN, outBlob);
            if (!ok || outBlob.pbData == null || outBlob.cbData < 0) {
                throw new IOException("Could not unprotect Windows DPAPI payload (error " + Native.getLastError() + ").");
            }
            return outBlob.pbData.getByteArray(0, outBlob.cbData);
        } catch (LinkageError failure) {
            throw new IOException("Windows DPAPI native library is unavailable.", failure);
        } finally {
            if (inputMem != null) inputMem.clear();
            if (outBlob.pbData != null) {
                if (outBlob.cbData > 0) outBlob.pbData.setMemory(0, outBlob.cbData, (byte) 0);
                Kernel32.INSTANCE.LocalFree(outBlob.pbData);
            }
        }
    }

    /** Restricts a Windows NTFS file or directory DACL strictly to its owning user principal. */
    public static void restrictNtfsOwnerOnly(Path path) {
        if (path == null || !isWindows() || !Files.exists(path)) return;
        try {
            AclFileAttributeView aclView = Files.getFileAttributeView(path, AclFileAttributeView.class);
            if (aclView == null) return;
            UserPrincipal owner = aclView.getOwner();
            if (owner == null) {
                String currentUser = System.getProperty("user.name", "");
                if (currentUser.isBlank()) return;
                owner = path.getFileSystem().getUserPrincipalLookupService().lookupPrincipalByName(currentUser);
            }
            boolean isDir = Files.isDirectory(path);
            EnumSet<AclEntryPermission> perms = EnumSet.allOf(AclEntryPermission.class);
            AclEntry.Builder builder = AclEntry.newBuilder()
                    .setType(AclEntryType.ALLOW)
                    .setPrincipal(owner)
                    .setPermissions(perms);
            if (isDir) {
                builder.setFlags(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT);
            }
            aclView.setAcl(List.of(builder.build()));
        } catch (UnsupportedOperationException | IOException | SecurityException ignored) {
            // Non-NTFS volumes or restricted filesystems gracefully skip ACL adjustment.
        }
    }

    private static Memory allocateBlobMemory(byte[] bytes) {
        if (bytes.length == 0) return new Memory(1);
        Memory memory = new Memory(bytes.length);
        memory.write(0, bytes, 0, bytes.length);
        return memory;
    }

    public static class DATA_BLOB extends Structure {
        public int cbData;
        public Pointer pbData;

        @Override
        protected List<String> getFieldOrder() {
            return List.of("cbData", "pbData");
        }
    }

    private interface Crypt32 extends StdCallLibrary {
        Crypt32 INSTANCE = Native.load("crypt32", Crypt32.class, W32APIOptions.UNICODE_OPTIONS);

        boolean CryptProtectData(DATA_BLOB pDataIn, WString szDataDescr, DATA_BLOB pOptionalEntropy,
                                 Pointer pvReserved, Pointer pPromptStruct, int dwFlags, DATA_BLOB pDataOut);

        boolean CryptUnprotectData(DATA_BLOB pDataIn, Pointer ppszDataDescr, DATA_BLOB pOptionalEntropy,
                                   Pointer pvReserved, Pointer pPromptStruct, int dwFlags, DATA_BLOB pDataOut);
    }

    private interface Kernel32 extends StdCallLibrary {
        Kernel32 INSTANCE = Native.load("kernel32", Kernel32.class, W32APIOptions.UNICODE_OPTIONS);

        Pointer LocalFree(Pointer hMem);
    }
}
