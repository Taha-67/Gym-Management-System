package in.ironline.persistence;

import in.ironline.model.*;
import java.io.*;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;

public final class FileGymStore implements GymStore {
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

    private final Path file;

    public FileGymStore(Path directory, boolean demo) {
        file = directory.resolve(demo ? "demo.ser" : "gym.ser");
    }

    @Override
    public GymData load() throws IOException {
        try (ObjectInputStream input = new ObjectInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            input.setObjectInputFilter(FileGymStore::filter);
            if (Files.size(file) > MAX_BYTES || input.readInt() != FORMAT_VERSION) {
                throw new IOException("Unsupported data file size or version.");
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

    @Override
    public void save(GymData data) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "gym-", ".tmp");
        try {
            try (FileOutputStream bytes = new FileOutputStream(temporary.toFile());
                 ObjectOutputStream output = new ObjectOutputStream(new BufferedOutputStream(bytes))) {
                output.writeInt(FORMAT_VERSION);
                output.writeObject(data);
                output.flush();
                bytes.getFD().sync();
            }
            if (Files.size(temporary) > MAX_BYTES) throw new IOException("The data file reached its size limit.");
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static AutoCloseable lockDirectory(Path directory) throws IOException {
        Files.createDirectories(directory);
        FileChannel channel = FileChannel.open(directory.resolve("application.lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            FileLock lock = channel.tryLock();
            if (lock == null) throw new IOException("Ironline is already using this data folder.");
            return () -> {
                try (channel; lock) {
                    // Releasing the OS lock allows another Ironline window to open the data.
                }
            };
        } catch (IOException | OverlappingFileLockException failure) {
            channel.close();
            throw new IOException("Close any other Ironline window using this data folder and try again.", failure);
        }
    }
}
