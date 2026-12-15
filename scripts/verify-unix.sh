#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(CDPATH= cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)"
DIST="$ROOT/dist"

VERSION="$(python3 - "$ROOT/pom.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
ns = {'m': 'http://maven.apache.org/POM/4.0.0'}
print(root.findtext('m:version', namespaces=ns))
PY
)"

HOST_OS="$(uname -s)"
HOST_ARCH="$(uname -m)"
case "$HOST_OS:$HOST_ARCH" in
    Linux:x86_64|Linux:amd64) OS_SLUG="linux"; ARCH_SLUG="x64" ;;
    Linux:aarch64|Linux:arm64) OS_SLUG="linux"; ARCH_SLUG="arm64" ;;
    Darwin:arm64|Darwin:aarch64) OS_SLUG="macos"; ARCH_SLUG="arm64" ;;
    Darwin:x86_64) OS_SLUG="macos"; ARCH_SLUG="x64" ;;
    *) echo "Unsupported host: $HOST_OS $HOST_ARCH" >&2; exit 1 ;;
esac

verify_sha256() {
    local file_path="$1"
    local dir_path file_name
    dir_path="$(dirname "$file_path")"
    file_name="$(basename "$file_path")"
    if command -v sha256sum >/dev/null 2>&1; then
        (cd "$dir_path" && sha256sum -c "${file_name}.sha256")
    else
        (cd "$dir_path" && shasum -a 256 -c "${file_name}.sha256")
    fi
}

XVFB_PID=""
MOUNT_DIR=""
SCRATCH="$(mktemp -d "/tmp/GymStack portable check XXXXXX")"

cleanup() {
    if [[ -n "$MOUNT_DIR" ]] && mount | grep -qF "$MOUNT_DIR"; then
        hdiutil detach "$MOUNT_DIR" >/dev/null 2>&1 || true
    fi
    if [[ -n "$XVFB_PID" ]] && kill -0 "$XVFB_PID" 2>/dev/null; then
        kill -TERM "$XVFB_PID" >/dev/null 2>&1 || true
        wait "$XVFB_PID" 2>/dev/null || true
    fi
    rm -rf "$SCRATCH"
}
trap cleanup EXIT

ensure_linux_display() {
    if [[ "$OS_SLUG" != "linux" || -n "${DISPLAY:-}" ]]; then
        return 0
    fi
    local display_num=99
    while [[ -e "/tmp/.X${display_num}-lock" ]]; do
        display_num=$((display_num + 1))
    done
    Xvfb ":${display_num}" -screen 0 1920x1200x24 >/tmp/gymstack-xvfb.log 2>&1 &
    XVFB_PID=$!
    export DISPLAY=":${display_num}"
    for _ in $(seq 1 30); do
        if [[ -e "/tmp/.X11-unix/X${display_num}" ]]; then
            return 0
        fi
        sleep 0.2
    done
    echo "Xvfb failed to start on DISPLAY=$DISPLAY" >&2
    cat /tmp/gymstack-xvfb.log >&2 || true
    exit 1
}

smoke_launch() {
    local cmd_path="$1"
    local profile_dir="$2"
    local data_subpath="$3"
    local demo_file="$profile_dir/$data_subpath/demo.db"
    local lock_file="$profile_dir/$data_subpath/application.lock"

    rm -rf "$profile_dir"
    mkdir -p "$profile_dir"

    local pid
    if [[ "$OS_SLUG" == "linux" ]]; then
        ensure_linux_display
        env -u JAVA_HOME DISPLAY="$DISPLAY" XDG_DATA_HOME="$profile_dir" PATH="/usr/bin:/bin" "$cmd_path" >/tmp/gymstack-smoke.log 2>&1 &
        pid=$!
    else
        # OpenJDK on macOS resolves user.home from getpwuid rather than $HOME; pass --data-dir to isolate the CI profile.
        env -u JAVA_HOME "$cmd_path" "--data-dir=$profile_dir/$data_subpath" >/tmp/gymstack-smoke.log 2>&1 &
        pid=$!
    fi

    local deadline=$((SECONDS + 60))
    while ((SECONDS < deadline)); do
        if ! kill -0 "$pid" 2>/dev/null; then
            echo "GymStack exited prematurely during startup. Log:" >&2
            cat /tmp/gymstack-smoke.log >&2 || true
            exit 1
        fi
        if [[ -f "$demo_file" && -f "$lock_file" ]]; then
            sleep 1
            if kill -0 "$pid" 2>/dev/null; then
                echo "Verified startup and Demo workspace initialization via $cmd_path ($demo_file)"
                kill -TERM "$pid" 2>/dev/null || true
                wait "$pid" 2>/dev/null || true
                return 0
            fi
        fi
        sleep 0.5
    done

    echo "Timed out waiting for Demo initialization ($demo_file). Log:" >&2
    cat /tmp/gymstack-smoke.log >&2 || true
    kill -KILL "$pid" 2>/dev/null || true
    wait "$pid" 2>/dev/null || true
    exit 1
}

if [[ "$OS_SLUG" == "linux" ]]; then
    TAR_PATH="$DIST/GymStack-${VERSION}-linux-${ARCH_SLUG}.tar.gz"
    verify_sha256 "$TAR_PATH"
    EXTRACT_DIR="$SCRATCH/Extracted Space Path"
    mkdir -p "$EXTRACT_DIR"
    tar -xzf "$TAR_PATH" -C "$EXTRACT_DIR"
    smoke_launch "$EXTRACT_DIR/GymStack/bin/GymStack" "$SCRATCH/profile-tar" "GymStack/data"

    DEB_PATH="$DIST/GymStack-${VERSION}-linux-${ARCH_SLUG}.deb"
    if [[ -f "$DEB_PATH" ]]; then
        verify_sha256 "$DEB_PATH"
        if [[ "${GYMSTACK_VERIFY_DEB_EXTRACT:-0}" != "1" ]] &&
           { [[ "$(id -u)" -eq 0 ]] || (command -v sudo >/dev/null 2>&1 && sudo -n true 2>/dev/null); }; then
            sudo apt-get install -y "$DEB_PATH"
            smoke_launch "/opt/gymstack/bin/GymStack" "$SCRATCH/profile-deb" "GymStack/data"
        else
            DEB_EXTRACT="$SCRATCH/Debian Extracted Space Path"
            mkdir -p "$DEB_EXTRACT"
            dpkg-deb -x "$DEB_PATH" "$DEB_EXTRACT"
            smoke_launch "$DEB_EXTRACT/opt/gymstack/bin/GymStack" "$SCRATCH/profile-deb" "GymStack/data"
            echo "Verified the extracted .deb launcher. System installation was skipped."
        fi
    fi
else
    DMG_PATH="$DIST/GymStack-${VERSION}-macos-${ARCH_SLUG}.dmg"
    verify_sha256 "$DMG_PATH"
    MOUNT_DIR="$SCRATCH/dmg-mount"
    mkdir -p "$MOUNT_DIR"
    hdiutil attach "$DMG_PATH" -mountpoint "$MOUNT_DIR" -nobrowse -readonly >/dev/null

    APP_COPY="$SCRATCH/Installed Space Path/GymStack.app"
    mkdir -p "$(dirname "$APP_COPY")"
    cp -R "$MOUNT_DIR/GymStack.app" "$APP_COPY"
    codesign --verify --deep --strict "$APP_COPY"
    hdiutil detach "$MOUNT_DIR" >/dev/null
    MOUNT_DIR=""

    smoke_launch "$APP_COPY/Contents/MacOS/GymStack" "$SCRATCH/profile-dmg" "Library/Application Support/GymStack/data"
fi
