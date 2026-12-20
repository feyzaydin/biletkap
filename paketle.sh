#!/usr/bin/env bash
# Biletix kurulum paketi üretir (3. Kişi – canlıya alma).
# Kullanım:  bash paketle.sh            → dist/ altında .deb ve SHA256SUMS
#            bash paketle.sh 1.0.1      → sürüm numarası vererek
#
# Ne yapar?
#  1) Maven ile projeyi derler ve jar'ını üretir (testler IntelliJ'de ayrıca çalıştırılır).
#  2) Bağımlılıkları (JavaFX, ZXing) tek klasöre toplar.
#  3) JDK'nın jpackage aracıyla, içinde kendi Java'sı olan bir .deb kurulum paketi üretir
#     (kuran kişinin bilgisayarında Java ya da IntelliJ olması gerekmez).
#  4) Paketin SHA-256 özetini SHA256SUMS dosyasına yazar: indiren kişi dosyanın yolda
#     değiştirilmediğini "sha256sum -c SHA256SUMS" ile doğrulayabilir.
set -euo pipefail
cd "$(dirname "$0")"

JDK="${JAVA_HOME:-$(ls -d "$HOME"/.jdks/openjdk-27* 2>/dev/null | head -1)}"
if [ -z "$JDK" ] || [ ! -x "$JDK/bin/jpackage" ]; then
  echo "JDK 27 bulunamadı. JAVA_HOME'u JDK klasörüne ayarlayın (ör. export JAVA_HOME=~/.jdks/openjdk-27...)." >&2
  exit 1
fi
export JAVA_HOME="$JDK"
export PATH="$JDK/bin:$PATH"
SURUM="${1:-1.0.0}"
JAR="biletix-1.0-SNAPSHOT.jar"

echo "==> JDK: $(java -version 2>&1 | head -1)"
echo "==> 1/4 Derleniyor..."
chmod +x mvnw
./mvnw -q -B clean package -DskipTests

echo "==> 2/4 Bağımlılıklar toplanıyor..."
./mvnw -q -B dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=target/paket
cp "target/$JAR" target/paket/

echo "==> 3/4 Kurulum paketi üretiliyor (bir-iki dakika sürebilir)..."
rm -rf dist && mkdir dist
jpackage --type deb --name biletix --app-version "$SURUM" \
  --input target/paket --main-jar "$JAR" --main-class com.biletix.biletix.Launcher \
  --dest dist --vendor "Biletix Ekibi" --description "Etkinlik ve konser bilet uygulamasi" \
  --linux-shortcut --linux-menu-group "Office" \
  --java-options "-Dfile.encoding=UTF-8"

echo "==> 4/4 SHA-256 özeti yazılıyor..."
(cd dist && sha256sum ./*.deb > SHA256SUMS && cat SHA256SUMS)
echo "Tamam: dist/ klasörüne bakın."
