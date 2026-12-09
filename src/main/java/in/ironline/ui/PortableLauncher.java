package in.ironline.ui;

import java.nio.file.Path;
import java.util.Arrays;

/** Entry point for the bundled Windows launcher. The Maven developer launcher uses GymApp directly. */
public final class PortableLauncher {
    private PortableLauncher() {}

    public static void main(String[] args) {
        if (Arrays.stream(args).anyMatch(arg -> arg.startsWith("--data-dir="))) {
            GymApp.main(args);
            return;
        }

        String localAppData = System.getenv("LOCALAPPDATA");
        Path profile = localAppData == null || localAppData.isBlank()
                ? Path.of(System.getProperty("user.home"), "AppData", "Local")
                : Path.of(localAppData);
        String[] options = Arrays.copyOf(args, args.length + 1);
        options[args.length] = "--data-dir=" + profile.resolve("GymStack").resolve("data");
        GymApp.main(options);
    }
}
