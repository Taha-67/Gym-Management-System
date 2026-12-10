package in.ironline.ui;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;

/** Tint the system-drawn frame. Windows continues to own hit testing, Snap and window commands. */
final class WindowsCaption {
    private WindowsCaption() {}

    private interface Windows extends StdCallLibrary {
        interface Visitor extends StdCallCallback {
            boolean visit(Pointer window, Pointer context);
        }
        boolean EnumWindows(Visitor visitor, Pointer context);
        int GetWindowThreadProcessId(Pointer window, IntByReference process);
        int GetWindowTextW(Pointer window, char[] title, int capacity);
    }

    private interface Compositor extends StdCallLibrary {
        int DwmSetWindowAttribute(Pointer window, int attribute, IntByReference value, int bytes);
    }

    static void style(String title) {
        if (!System.getProperty("os.name", "").startsWith("Windows")
                || Boolean.getBoolean("gymstack.systemCaption")) return;
        try {
            Windows windows = Native.load("user32", Windows.class);
            Compositor compositor = Native.load("dwmapi", Compositor.class);
            long pid = ProcessHandle.current().pid();
            IntByReference owner = new IntByReference();
            windows.EnumWindows((window, ignored) -> {
                windows.GetWindowThreadProcessId(window, owner);
                if (Integer.toUnsignedLong(owner.getValue()) != pid) return true;
                char[] name = new char[title.length() + 2];
                windows.GetWindowTextW(window, name, name.length);
                if (!title.equals(Native.toString(name))) return true;
                // Immersive dark mode, then Windows 11 caption colour (COLORREF, 0x00BBGGRR).
                compositor.DwmSetWindowAttribute(window, 20, new IntByReference(1), Integer.BYTES);
                compositor.DwmSetWindowAttribute(window, 35, new IntByReference(0x00282725), Integer.BYTES);
                return false;
            }, null);
        } catch (LinkageError | SecurityException unavailable) {
            // The decorated stage is fully functional with the system caption.
        }
    }
}
