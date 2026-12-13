package in.ironline.ui;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PortableLauncherTest {
    @Test
    void usesLocalAppDataOnWindowsWhenPresent() {
        assertEquals(
                Path.of("D:/Profiles/Alex/AppData/Local/GymStack/data"),
                PortableLauncher.defaultDataDirectory(
                        "Windows 11", "C:/Users/Alex", "D:/Profiles/Alex/AppData/Local", "/ignored"));
    }

    @Test
    void fallsBackToUserHomeAppDataOnWindowsWhenLocalAppDataBlank() {
        assertEquals(
                Path.of("/Users/Alex/AppData/Local/GymStack/data"),
                PortableLauncher.defaultDataDirectory("Windows 11", "/Users/Alex", "  ", null));
    }

    @Test
    void usesLibraryApplicationSupportOnMacOs() {
        assertEquals(
                Path.of("/Users/alex/Library/Application Support/GymStack/data"),
                PortableLauncher.defaultDataDirectory("Mac OS X", "/Users/alex", "/ignored", "/ignored"));
    }

    @Test
    void honorsAbsoluteXdgDataHomeOnLinuxAndFallsBackOtherwise() {
        assertEquals(
                Path.of("/custom/xdg/GymStack/data"),
                PortableLauncher.defaultDataDirectory("Linux", "/home/alex", null, "/custom/xdg"));
        assertEquals(
                Path.of("/home/alex/.local/share/GymStack/data"),
                PortableLauncher.defaultDataDirectory("Linux", "/home/alex", null, "relative/xdg"));
        assertEquals(
                Path.of("/home/alex/.local/share/GymStack/data"),
                PortableLauncher.defaultDataDirectory("Linux", "/home/alex", null, null));
    }
}
