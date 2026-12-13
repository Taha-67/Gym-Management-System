package in.ironline.persistence;

import java.nio.file.Path;
import java.time.Instant;

public record BackupEntry(Path file, Kind kind, Instant createdAt, long bytes, ChecksumStatus checksum) {
    public enum Kind {
        AUTO("Auto"), MANUAL("Manual"), SAFETY("Safety");

        private final String label;

        Kind(String label) { this.label = label; }
        public String label() { return label; }
    }

    public enum ChecksumStatus {
        VERIFIED("SHA-256 verified"),
        MISSING("No checksum file"),
        MISMATCH("Checksum mismatch");

        private final String label;

        ChecksumStatus(String label) { this.label = label; }
        public String label() { return label; }
    }
}
