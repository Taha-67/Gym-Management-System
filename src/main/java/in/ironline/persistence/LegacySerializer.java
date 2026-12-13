package in.ironline.persistence;

import in.ironline.model.*;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;

/** Read-only reader for legacy v1 Java-serialized workspace archives (.ser). */
final class LegacySerializer {
    private static final int FORMAT_VERSION = 1;
    private static final long MAX_BYTES = 32L * 1024 * 1024;
    private static final Set<String> ALLOWED = Set.of(
            GymData.class.getName(), GymData.class.getName() + "$StoredData",
            Member.class.getName(), Person.class.getName(), Trainer.class.getName(),
            Plan.class.getName(), Plan.Term.class.getName(), Membership.class.getName(),
            Payment.class.getName(), Payment.Method.class.getName(),
            Activity.class.getName(), Activity.Kind.class.getName(),
            BigDecimal.class.getName(), BigInteger.class.getName(), Number.class.getName(),
            UUID.class.getName(), ArrayList.class.getName(), String.class.getName(),
            Object.class.getName(), Enum.class.getName(), "java.time.Ser", "java.time.LocalDate"
    );

    private LegacySerializer() {}

    static GymData read(Path file) throws IOException {
        try (ObjectInputStream input = new ObjectInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            input.setObjectInputFilter(LegacySerializer::filter);
            if (Files.size(file) > MAX_BYTES || input.readInt() != FORMAT_VERSION) {
                throw new IOException("Unsupported legacy data file size or version.");
            }
            if (input.readObject() instanceof GymData data) return data;
            throw new IOException("The expected gym records were missing.");
        } catch (NoSuchFileException missing) {
            return null;
        } catch (ClassNotFoundException | RuntimeException | IOException failure) {
            throw new IOException("Could not open " + file.getFileName()
                    + ". The original file has been preserved. " + failure.getMessage(), failure);
        }
    }

    private static ObjectInputFilter.Status filter(ObjectInputFilter.FilterInfo info) {
        if (info.depth() > 24 || info.references() > 1_000_000
                || info.streamBytes() > MAX_BYTES || info.arrayLength() > 200_000) {
            return ObjectInputFilter.Status.REJECTED;
        }
        Class<?> type = info.serialClass();
        if (type == null) return ObjectInputFilter.Status.UNDECIDED;
        while (type.isArray()) type = type.getComponentType();
        return type.isPrimitive() || ALLOWED.contains(type.getName())
                ? ObjectInputFilter.Status.ALLOWED : ObjectInputFilter.Status.REJECTED;
    }
}
