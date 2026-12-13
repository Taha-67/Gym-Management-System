package in.ironline.model;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.EnumSet;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

public record WorkspaceSettings(String gymName, String branch, String location, LocalTime opens, LocalTime closes,
                                Set<DayOfWeek> openDays, Payment.Method paymentMethod, boolean renewalBadge) {
    public WorkspaceSettings {
        gymName = gymName == null ? "" : gymName;
        branch = branch == null ? "" : branch;
        location = location == null ? "" : location;
        openDays = openDays == null ? Set.of() : Set.copyOf(openDays);
        if ((opens == null) != (closes == null) || (opens != null && !closes.isAfter(opens))) {
            throw new IllegalArgumentException("Opening and closing times must be on the same day, with closing after opening.");
        }
    }

    public static WorkspaceSettings defaults(boolean demo) {
        return demo ? new WorkspaceSettings("GymStack Demo", "Central branch", "", LocalTime.of(6, 0),
                LocalTime.of(22, 0), EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.SATURDAY), null, true)
                : new WorkspaceSettings("", "", "", null, null, EnumSet.allOf(DayOfWeek.class), null, true);
    }

    public static WorkspaceSettings load(Path file, WorkspaceSettings defaults) throws IOException {
        Properties values = new Properties();
        try (var input = Files.newInputStream(file)) {
            values.load(input);
        } catch (NoSuchFileException missing) {
            return defaults;
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Workspace settings could not be read.", invalid);
        }
        try {
            var days = EnumSet.noneOf(DayOfWeek.class);
            String savedDays = values.getProperty("openDays", "");
            if (!savedDays.isEmpty()) {
                for (String day : savedDays.split(",")) days.add(DayOfWeek.valueOf(day));
            }
            String method = values.getProperty("paymentMethod", "");
            String open = values.getProperty("opens", "");
            String close = values.getProperty("closes", "");
            return new WorkspaceSettings(values.getProperty("gymName", ""), values.getProperty("branch", ""),
                    values.getProperty("location", ""), open.isEmpty() ? null : LocalTime.parse(open),
                    close.isEmpty() ? null : LocalTime.parse(close), days,
                    method.isEmpty() ? null : Payment.Method.valueOf(method),
                    Boolean.parseBoolean(values.getProperty("renewalBadge", "true")));
        } catch (IllegalArgumentException | DateTimeParseException invalid) {
            throw new IOException("Workspace settings contain invalid values.", invalid);
        }
    }

    public void save(Path file) throws IOException {
        Properties values = new Properties();
        values.setProperty("gymName", gymName);
        values.setProperty("branch", branch);
        values.setProperty("location", location);
        values.setProperty("opens", opens == null ? "" : opens.toString());
        values.setProperty("closes", closes == null ? "" : closes.toString());
        values.setProperty("openDays", openDays.stream().sorted().map(DayOfWeek::name).collect(Collectors.joining(",")));
        values.setProperty("paymentMethod", paymentMethod == null ? "" : paymentMethod.name());
        values.setProperty("renewalBadge", Boolean.toString(renewalBadge));
        Files.createDirectories(file.getParent());
        Path pending = Files.createTempFile(file.getParent(), "settings-", ".tmp");
        try {
            try (var output = Files.newOutputStream(pending)) {
                values.store(output, "GymStack workspace settings");
            }
            Files.move(pending, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    public String hours(DayOfWeek day) {
        if (opens == null) return "Hours not set";
        return openDays.contains(day) ? opens + "–" + closes : "Closed";
    }
}
