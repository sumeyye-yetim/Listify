#!/usr/bin/env bash
# Listify'ı Windows yükleyicisi (.msi) olarak paketler.
#
# Kullanım (Git Bash, proje klasöründen):   ./scripts/package-windows.sh
# Çıktı:                                    target/dist/Listify-<sürüm>.msi
#
# Gerekenler: Maven, JDK 17 (jpackage içerir) ve WiX Toolset 3.x (candle.exe, light.exe PATH'te).
# Yükleyici kendi Java 17 + JavaFX çalışma ortamını içerir; Java kurulu olması gerekmez.
set -euo pipefail

cd "$(dirname "$0")/.."

APP_NAME="Listify"
APP_VERSION="${APP_VERSION:-1.0.0}"
MAIN_CLASS="com.mycompany.listify.ui.App"
# Sabit kalmalı: yeni sürüm kurulunca eskisinin yerine geçmesini sağlar
UPGRADE_UUID="e9be89d8-59f3-4cbf-ad18-75c24d3c9af9"
OUT="target/package"
DIST="target/dist"

JDK="${LISTIFY_JDK:-${JAVA_HOME:-}}"
if [[ -z "$JDK" || ! -x "$JDK/bin/jpackage" && ! -x "$JDK/bin/jpackage.exe" ]]; then
    echo "JDK 17 bulunamadı: LISTIFY_JDK veya JAVA_HOME ayarlayın." >&2
    exit 1
fi
echo "JDK: $JDK"

# ---- 1. Derle, jar'ı ve bağımlılıkları topla ----
mvn -q -B clean package -DskipTests
rm -rf "$OUT" "$DIST"
mkdir -p "$OUT/deps" "$OUT/input" "$OUT/fxmods" "$DIST"
mvn -q -B dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory="$OUT/deps"

JAR="$(ls target/"$APP_NAME"-*.jar | head -1)"
cp "$JAR" "$OUT/input/"

for f in "$OUT"/deps/*.jar; do
    name="$(basename "$f")"
    case "$name" in
        javafx-*-win*.jar) cp "$f" "$OUT/fxmods/" ;;   # JavaFX modülleri (yerel kütüphanelerle)
        javafx-*.jar)      ;;                           # boş platform-bağımsız jar'lar
        *)                 cp "$f" "$OUT/input/" ;;     # sqlite-jdbc vb. -> classpath
    esac
done

# ---- 2. jpackage (.msi) ----
"$JDK/bin/jpackage" \
    --type msi \
    --name "$APP_NAME" \
    --app-version "$APP_VERSION" \
    --vendor "Listify" \
    --description "Desktop task manager with a Pomodoro timer" \
    --icon "branding/listify-icon.ico" \
    --input "$OUT/input" \
    --main-jar "$(basename "$JAR")" \
    --main-class "$MAIN_CLASS" \
    --module-path "$OUT/fxmods" \
    --add-modules javafx.controls,javafx.fxml,javafx.media,java.sql,java.logging,java.naming,java.management,jdk.unsupported,jdk.localedata \
    --jlink-options "--strip-debug --no-man-pages --no-header-files --include-locales=en,tr" \
    --win-menu \
    --win-shortcut \
    --win-dir-chooser \
    --win-upgrade-uuid "$UPGRADE_UUID" \
    --dest "$DIST"

echo
echo "Hazır: $(ls "$DIST"/*.msi)"
