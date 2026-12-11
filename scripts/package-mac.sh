#!/usr/bin/env bash
# Listify'ı macOS uygulaması (Listify.app) olarak paketler.
#
# Kullanım (proje klasöründen):   ./scripts/package-mac.sh
# Çıktı:                          target/dist/Listify.app
#                                 target/dist/Listify-<sürüm>.dmg  (sürükle-bırak kurulum)
#
# Gerekenler: Maven, JDK 17 (jpackage içerir), macOS'un iconutil aracı.
# Uygulama kendi Java 17 + JavaFX çalışma ortamıyla gelir; çalıştırmak için
# bilgisayarda Java kurulu olması gerekmez. Veriler ~/.listify/listify.db'de tutulur.
set -euo pipefail

cd "$(dirname "$0")/.."

APP_NAME="Listify"
APP_VERSION="${APP_VERSION:-1.0.0}"       # jpackage "1.0-SNAPSHOT" kabul etmez; CI etiketten verir
MAIN_CLASS="com.mycompany.listify.ui.App"
OUT="target/package"
DIST="target/dist"

# ---- JDK 17 (bu makinenin mimarisine uygun olanı) ----
# LISTIFY_JDK verilirse o kullanılır (GitHub Actions'ta setup-java'nın kurduğu JDK).
ARCH="$(uname -m)"
JDK="${LISTIFY_JDK:-$(/usr/libexec/java_home -v 17 -a "$ARCH" 2>/dev/null || true)}"
if [[ -z "$JDK" || ! -x "$JDK/bin/jpackage" ]]; then
    echo "JDK 17 ($ARCH) bulunamadı. Kurmak için: brew install --cask temurin@17" >&2
    exit 1
fi
echo "JDK: $JDK"

# ---- 1. Derle, jar'ı ve bağımlılıkları topla ----
mvn -q clean package -DskipTests
rm -rf "$OUT" "$DIST"
mkdir -p "$OUT/deps" "$OUT/input" "$OUT/fxmods" "$DIST"
mvn -q dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory="$OUT/deps"

JAR="$(ls target/"$APP_NAME"-*.jar | head -1)"
cp "$JAR" "$OUT/input/"

for f in "$OUT"/deps/*.jar; do
    name="$(basename "$f")"
    case "$name" in
        javafx-*-mac*.jar) cp "$f" "$OUT/fxmods/" ;;   # JavaFX modülleri (yerel kütüphanelerle)
        javafx-*.jar)      ;;                           # boş platform-bağımsız jar'lar, gerek yok
        *)                 cp "$f" "$OUT/input/" ;;     # sqlite-jdbc vb. -> classpath
    esac
done

# ---- 2. branding/ PNG'lerinden macOS ikonu (.icns) ----
ICONSET="$OUT/$APP_NAME.iconset"
mkdir -p "$ICONSET"
for s in 16 32 128 256 512; do
    cp "branding/listify-icon-$s.png"          "$ICONSET/icon_${s}x${s}.png"
    cp "branding/listify-icon-$((s * 2)).png"  "$ICONSET/icon_${s}x${s}@2x.png"
done
iconutil -c icns "$ICONSET" -o "$OUT/$APP_NAME.icns"

# ---- 3. jpackage ----
# JavaFX modülleri jlink ile çalışma ortamına eklenir; uygulama jar'ı classpath'te kalır.
# Paket, eşitlenmeyen geçici bir klasörde oluşturulur: Desktop/Documents iCloud ile
# eşitleniyorsa macOS dosyalara "FinderInfo" ekler ve codesign (imzalama) başarısız olur.
BUILD_DIR="$(mktemp -d "${TMPDIR:-/tmp}/listify-package.XXXXXX")"
trap 'rm -rf "$BUILD_DIR"' EXIT
"$JDK/bin/jpackage" \
    --type app-image \
    --name "$APP_NAME" \
    --app-version "$APP_VERSION" \
    --vendor "Listify" \
    --mac-package-identifier "com.mycompany.listify" \
    --icon "$OUT/$APP_NAME.icns" \
    --input "$OUT/input" \
    --main-jar "$(basename "$JAR")" \
    --main-class "$MAIN_CLASS" \
    --module-path "$OUT/fxmods" \
    --add-modules javafx.controls,javafx.fxml,javafx.media,java.sql,java.logging,java.naming,java.management,jdk.unsupported,jdk.localedata \
    --jlink-options "--strip-debug --no-man-pages --no-header-files --include-locales=en,tr" \
    --dest "$BUILD_DIR"

# Proje klasörüne kopyala; eklenen ek öznitelikleri temizle ve imzayı doğrula
ditto --noextattr --noqtn "$BUILD_DIR/$APP_NAME.app" "$DIST/$APP_NAME.app"
xattr -cr "$DIST/$APP_NAME.app"
if codesign --verify --deep "$DIST/$APP_NAME.app" 2>/dev/null; then
    echo "İmza doğrulandı."
else
    echo "Uyarı: imza doğrulanamadı (iCloud eşitlemesi klasöre öznitelik eklemiş olabilir)." >&2
    echo "Doğrulanmış kopya için: cp -R \"$DIST/$APP_NAME.app\" /Applications/ ve xattr -cr ile temizleyin." >&2
fi

# ---- 4. .dmg (paylaşmak için) ----
# İçinde Listify.app ve Applications klasörüne bir kısayol olur; kullanıcı uygulamayı
# kısayolun üzerine sürükleyerek kurar. Geçici klasörde hazırlanır (iCloud sorunu, bkz. yukarı).
DMG_NAME="$APP_NAME-$APP_VERSION.dmg"
STAGE="$BUILD_DIR/dmg"
mkdir -p "$STAGE"
ditto --noextattr --noqtn "$BUILD_DIR/$APP_NAME.app" "$STAGE/$APP_NAME.app"
ln -s /Applications "$STAGE/Applications"
# hdiutil bazen "Resource busy" ile başarısız olur (özellikle CI makinelerinde); birkaç kez dene
for attempt in 1 2 3 4 5; do
    if hdiutil create -volname "$APP_NAME" -srcfolder "$STAGE" -fs HFS+ \
        -format UDZO -imagekey zlib-level=9 -ov "$BUILD_DIR/$DMG_NAME"; then
        break
    fi
    if [[ $attempt == 5 ]]; then
        echo "hdiutil create başarısız oldu." >&2
        exit 1
    fi
    echo "hdiutil create başarısız (deneme $attempt), tekrar deneniyor..." >&2
    sleep $((attempt * 5))
done
hdiutil verify "$BUILD_DIR/$DMG_NAME"
cp "$BUILD_DIR/$DMG_NAME" "$DIST/$DMG_NAME"
xattr -c "$DIST/$DMG_NAME" 2>/dev/null || true

echo
echo "Hazır: $DIST/$APP_NAME.app"
echo "       $DIST/$DMG_NAME"
echo "Uygulamalar klasörüne kopyalamak için: cp -R \"$DIST/$APP_NAME.app\" /Applications/"
