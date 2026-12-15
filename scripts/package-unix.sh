#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(CDPATH= cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)"

JDK_HOME="${1:-${JAVA_HOME:-}}"
if [[ -z "$JDK_HOME" ]]; then
    JAVA_BIN="$(command -v java || true)"
    if [[ -n "$JAVA_BIN" ]]; then
        JDK_HOME="$(python3 -c 'import os, sys; print(os.path.dirname(os.path.dirname(os.path.realpath(sys.argv[1]))))' "$JAVA_BIN")"
    fi
fi
if [[ -z "$JDK_HOME" || ! -f "$JDK_HOME/release" ]]; then
    echo "Set JAVA_HOME to a JDK 21 installation or pass JDK_HOME as argument." >&2
    exit 1
fi
JDK_HOME="$(CDPATH= cd -- "$JDK_HOME" && pwd)"
METADATA="$(cat "$JDK_HOME/release")"
if ! grep -Eq '^JAVA_VERSION="21(\.|")' <<<"$METADATA"; then
    echo "Expected JDK 21 in $JDK_HOME; found:" >&2
    echo "$METADATA" >&2
    exit 1
fi
for tool in jlink jpackage; do
    if [[ ! -x "$JDK_HOME/bin/$tool" ]]; then
        echo "Missing required JDK tool: $JDK_HOME/bin/$tool" >&2
        exit 1
    fi
done

HOST_OS="$(uname -s)"
HOST_ARCH="$(uname -m)"
case "$HOST_OS:$HOST_ARCH" in
    Linux:x86_64|Linux:amd64)
        OS_SLUG="linux"
        ARCH_SLUG="x64"
        DEB_ARCH="amd64"
        JAVAFX_CLASSIFIER="linux"
        ;;
    Linux:aarch64|Linux:arm64)
        OS_SLUG="linux"
        ARCH_SLUG="arm64"
        DEB_ARCH="arm64"
        JAVAFX_CLASSIFIER="linux-aarch64"
        ;;
    Darwin:arm64|Darwin:aarch64)
        OS_SLUG="macos"
        ARCH_SLUG="arm64"
        JAVAFX_CLASSIFIER="mac-aarch64"
        ;;
    Darwin:x86_64)
        OS_SLUG="macos"
        ARCH_SLUG="x64"
        JAVAFX_CLASSIFIER="mac"
        ;;
    *)
        echo "Unsupported Unix host for packaging: $HOST_OS $HOST_ARCH" >&2
        exit 1
        ;;
esac

read -r VERSION ARTIFACT_ID JAVAFX_VERSION JNA_VERSION SQLITE_VERSION PDFBOX_VERSION < <(python3 - "$ROOT/pom.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
ns = {'m': 'http://maven.apache.org/POM/4.0.0'}
version = root.findtext('m:version', namespaces=ns)
artifact = root.findtext('m:artifactId', namespaces=ns)
fx = root.findtext('m:properties/m:javafx.version', namespaces=ns)
pdfbox = root.findtext('m:properties/m:pdfbox.version', namespaces=ns) or ''
jna = ''
sqlite = ''
for dep in root.findall('m:dependencies/m:dependency', ns):
    aid = dep.findtext('m:artifactId', namespaces=ns)
    if aid == 'jna':
        jna = dep.findtext('m:version', namespaces=ns) or ''
    elif aid == 'sqlite-jdbc':
        sqlite = dep.findtext('m:version', namespaces=ns) or ''
print(version, artifact, fx, jna, sqlite, pdfbox)
PY
)
JAR="${ARTIFACT_ID}-${VERSION}.jar"

TARGET="$ROOT/target"
DIST="$ROOT/dist"
WORK="$TARGET/unix-setup-$(python3 -c 'import uuid; print(uuid.uuid4().hex)')"
APP_INPUT="$WORK/input"
RUNTIME="$WORK/runtime"
PAYLOAD="$WORK/payload"
mkdir -p "$APP_INPUT" "$PAYLOAD" "$DIST"

cleanup() {
    rm -rf "$WORK"
}
trap cleanup EXIT

pushd "$ROOT" >/dev/null
export JAVA_HOME="$JDK_HOME"

MVN_ARGS=(-B)
if [[ "${GYMSTACK_SKIP_TESTS:-0}" == "1" ]]; then
    MVN_ARGS+=(-DskipTests)
fi

"$ROOT/mvnw" "${MVN_ARGS[@]}" "-Djavafx.platform=$JAVAFX_CLASSIFIER" package

"$ROOT/mvnw" -B \
    org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies \
    -DincludeScope=runtime \
    -DincludeGroupIds=org.openjfx \
    "-DincludeClassifiers=$JAVAFX_CLASSIFIER" \
    "-Djavafx.platform=$JAVAFX_CLASSIFIER" \
    "-DoutputDirectory=$APP_INPUT"

"$ROOT/mvnw" -B \
    org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies \
    -DincludeScope=runtime \
    -DincludeGroupIds=net.java.dev.jna,io.github.willena,org.apache.pdfbox,commons-logging \
    "-Djavafx.platform=$JAVAFX_CLASSIFIER" \
    "-DoutputDirectory=$APP_INPUT"

cp "$TARGET/$JAR" "$APP_INPUT/"
for mod in base graphics controls; do
    fx_jar="$APP_INPUT/javafx-${mod}-${JAVAFX_VERSION}-${JAVAFX_CLASSIFIER}.jar"
    if [[ ! -f "$fx_jar" ]]; then
        echo "Missing OpenJFX artifact: $fx_jar" >&2
        exit 1
    fi
done

"$JDK_HOME/bin/jlink" \
    --add-modules java.desktop,java.logging,java.sql,java.xml,jdk.unsupported,jdk.localedata \
    --include-locales en,hi,de,fr,es,ja,ar \
    --strip-debug \
    --no-header-files \
    --no-man-pages \
    --compress=zip-6 \
    --output "$RUNTIME"

NOTICES="$WORK/release-notices"
mkdir -p "$NOTICES"
cp -R "$ROOT/licenses" "$NOTICES/"
cp "$ROOT/INSTALL.md" "$ROOT/docs/SECURITY_AND_PRIVACY.md" "$NOTICES/"
cp "$TARGET/GymStack-maven-sbom.json" "$NOTICES/licenses/"
printf '%s\n' "$METADATA" > "$NOTICES/licenses/Runtime-build.txt"
(
    cd "$APP_INPUT"
    if command -v sha256sum >/dev/null 2>&1; then
        sha256sum -- *.jar
    else
        shasum -a 256 -- *.jar
    fi
) > "$NOTICES/licenses/Application-jars.sha256"

stage_project_source() {
    local dest="$1"
    local paths=(
        src/main src/test .mvn/wrapper .github/workflows
        tests/browser/.gitignore tests/browser/package.json tests/browser/package-lock.json
        tests/browser/playwright.config.mjs tests/browser/server.mjs tests/browser/showcase.spec.mjs tests/browser/operations.spec.mjs
        scripts/package-local-setup.ps1 scripts/verify-portable.ps1 scripts/gymstack.ico
        scripts/package-unix.sh scripts/verify-unix.sh scripts/gymstack.png
        docs/gymstack-logo.svg docs/screenshots docs/design-reference docs/releases
        docs/CROSS_PLATFORM_AND_COMMERCIAL_READINESS.md docs/SECURITY_AND_PRIVACY.md docs/v2-commercial-readiness.md
        docs/final-desktop/interaction.mp4 docs/final-desktop/exact-dashboard site licenses
        pom.xml mvnw mvnw.cmd launch.cmd launch.sh .gitignore .gitattributes
        README.md DESIGN.md INSTALL.md AGENTS.md
    )
    for rel in "${paths[@]}"; do
        mkdir -p "$(dirname "$dest/$rel")"
        cp -R "$ROOT/$rel" "$dest/$rel"
    done
}

write_sha256() {
    local file_path="$1"
    local dir_path file_name hash
    dir_path="$(dirname "$file_path")"
    file_name="$(basename "$file_path")"
    if command -v sha256sum >/dev/null 2>&1; then
        hash="$(cd "$dir_path" && sha256sum "$file_name" | awk '{print $1}')"
    else
        hash="$(cd "$dir_path" && shasum -a 256 "$file_name" | awk '{print $1}')"
    fi
    printf '%s  %s\n' "$hash" "$file_name" > "${file_path}.sha256"
    echo "Created $file_path"
    echo "SHA-256 $hash"
}

if [[ "$OS_SLUG" == "linux" ]]; then
    "$JDK_HOME/bin/jpackage" \
        --type app-image \
        --name GymStack \
        --app-version "$VERSION" \
        --dest "$PAYLOAD" \
        --input "$APP_INPUT" \
        --main-jar "$JAR" \
        --main-class in.ironline.ui.PortableLauncher \
        --runtime-image "$RUNTIME" \
        --icon "$ROOT/scripts/gymstack.png" \
        --description "GymStack Gym Management System"

    IMAGE="$PAYLOAD/GymStack"
    stage_project_source "$IMAGE/Project Source"
    cp -R "$NOTICES/." "$IMAGE/"

    for rel in "bin/GymStack" "lib/runtime/legal/java.base/LICENSE" "lib/app/$JAR" "lib/app/GymStack.cfg" "lib/app/jna-${JNA_VERSION}.jar" "lib/app/sqlite-jdbc-${SQLITE_VERSION}.jar" "lib/app/pdfbox-${PDFBOX_VERSION}.jar" "INSTALL.md" "licenses/README.md" "licenses/Inter-OFL.txt" "licenses/OpenJFX/LICENSE" "Project Source/pom.xml"; do
        if [[ ! -f "$IMAGE/$rel" ]]; then
            echo "Staged Linux image is missing: $rel" >&2
            exit 1
        fi
    done
    for mod in base graphics controls; do
        if [[ ! -f "$IMAGE/lib/app/javafx-${mod}-${JAVAFX_VERSION}-${JAVAFX_CLASSIFIER}.jar" ]]; then
            echo "Staged Linux image is missing JavaFX $mod" >&2
            exit 1
        fi
    done

    TAR_NAME="GymStack-${VERSION}-linux-${ARCH_SLUG}.tar.gz"
    TAR_PATH="$DIST/$TAR_NAME"
    tar -C "$PAYLOAD" -czf "$TAR_PATH" GymStack
    write_sha256 "$TAR_PATH"

    if command -v dpkg-deb >/dev/null 2>&1 && command -v fakeroot >/dev/null 2>&1; then
        DEB_OUT="$WORK/deb"
        mkdir -p "$DEB_OUT"
        "$JDK_HOME/bin/jpackage" \
            --type deb \
            --name GymStack \
            --vendor "Taha-67" \
            --linux-package-name gymstack \
            --linux-deb-maintainer "225175886+Taha-67@users.noreply.github.com" \
            --linux-menu-group Office \
            --linux-shortcut \
            --app-version "$VERSION" \
            --dest "$DEB_OUT" \
            --input "$APP_INPUT" \
            --main-jar "$JAR" \
            --main-class in.ironline.ui.PortableLauncher \
            --runtime-image "$RUNTIME" \
            --icon "$ROOT/scripts/gymstack.png" \
            --app-content "$NOTICES" \
            --description "GymStack Gym Management System"
        BUILT_DEB="$(find "$DEB_OUT" -maxdepth 1 -type f -name '*.deb' | head -n 1)"
        if [[ -z "$BUILT_DEB" ]]; then
            echo "jpackage did not emit a .deb file." >&2
            exit 1
        fi
        DEB_PATH="$DIST/GymStack-${VERSION}-linux-${ARCH_SLUG}.deb"
        mv "$BUILT_DEB" "$DEB_PATH"
        write_sha256 "$DEB_PATH"
    else
        echo "Skipping .deb package creation because dpkg-deb or fakeroot is unavailable."
    fi
else
    ICONSET="$WORK/gymstack.iconset"
    ICNS="$WORK/gymstack.icns"
    mkdir -p "$ICONSET"
    for px in 16 32 64 128 256 512; do
        sips -z "$px" "$px" "$ROOT/scripts/gymstack.png" --out "$ICONSET/icon_${px}x${px}.png" >/dev/null
    done
    cp "$ICONSET/icon_32x32.png" "$ICONSET/icon_16x16@2x.png"
    cp "$ICONSET/icon_64x64.png" "$ICONSET/icon_32x32@2x.png"
    cp "$ICONSET/icon_256x256.png" "$ICONSET/icon_128x128@2x.png"
    cp "$ICONSET/icon_512x512.png" "$ICONSET/icon_256x256@2x.png"
    cp "$ICONSET/icon_512x512.png" "$ICONSET/icon_512x512@2x.png"
    iconutil -c icns "$ICONSET" -o "$ICNS"

    "$JDK_HOME/bin/jpackage" \
        --type app-image \
        --name GymStack \
        --vendor "Taha-67" \
        --mac-app-category public.app-category.business \
        --app-version "${VERSION%-SNAPSHOT}" \
        --dest "$PAYLOAD" \
        --input "$APP_INPUT" \
        --main-jar "$JAR" \
        --main-class in.ironline.ui.PortableLauncher \
        --runtime-image "$RUNTIME" \
        --icon "$ICNS" \
        --mac-package-identifier in.ironline.gymstack \
        --description "GymStack Gym Management System"

    APP_BUNDLE="$PAYLOAD/GymStack.app"
    codesign --force --deep --sign - "$APP_BUNDLE"
    codesign --verify --deep --strict "$APP_BUNDLE"

    DMG_STAGE="$WORK/dmg-stage"
    mkdir -p "$DMG_STAGE"
    cp -R "$APP_BUNDLE" "$DMG_STAGE/GymStack.app"
    ln -s /Applications "$DMG_STAGE/Applications"
    cp -R "$NOTICES/." "$DMG_STAGE/"

    DMG_PATH="$DIST/GymStack-${VERSION}-macos-${ARCH_SLUG}.dmg"
    # Prevent Spotlight from indexing the staging folder and retry transient hdiutil Volume locks on CI runners.
    touch "$DMG_STAGE/.metadata_never_index"
    for attempt in 1 2 3 4; do
        rm -f "$DMG_PATH"
        if hdiutil create -volname "GymStack $VERSION" -srcfolder "$DMG_STAGE" -ov -format UDZO "$DMG_PATH" >/dev/null; then
            break
        fi
        if [[ "$attempt" -eq 4 ]]; then
            echo "hdiutil create failed after 4 attempts." >&2
            exit 1
        fi
        sleep 3
    done
    write_sha256 "$DMG_PATH"
fi

popd >/dev/null
