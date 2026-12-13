package in.ironline.ui;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

/** Entry point for bundled native launchers. Maven developer launches use GymApp directly. */
public final class PortableLauncher {
    private PortableLauncher() {}

    public static void main(String[] args) {
        if (Arrays.stream(args).anyMatch(arg -> arg.startsWith("--data-dir="))) {
            GymApp.main(args);
            return;
        }

        Path dataDirectory = defaultDataDirectory(
                System.getProperty("os.name", ""),
                System.getProperty("user.home", "."),
                System.getenv("LOCALAPPDATA"),
                System.getenv("XDG_DATA_HOME"));
        String[] options = Arrays.copyOf(args, args.length + 1);
        options[args.length] = "--data-dir=" + dataDirectory;
        GymApp.main(options);
    }

    static Path defaultDataDirectory(String osName, String userHome, String localAppData, String xdgDataHome) {
        String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        Path home = Path.of(userHome == null || userHome.isBlank() ? "." : userHome);
        Path base;
        if (os.startsWith("windows")) {
            base = localAppData != null && !localAppData.isBlank()
                    ? Path.of(localAppData)
                    : home.resolve("AppData").resolve("Local");
        } else if (os.contains("mac") || os.contains("darwin")) {
            base = home.resolve("Library").resolve("Application Support");
        } else {
            Path baseDir = null;
            if (xdgDataHome != null && !xdgDataHome.isBlank()) {
                Path candidate = Path.of(xdgDataHome);
                if (candidate.isAbsolute() || xdgDataHome.startsWith("/")) baseDir = candidate;
            }
            base = baseDir != null ? baseDir : home.resolve(".local").resolve("share");
        }
        return base.resolve("GymStack").resolve("data");
    }
}
