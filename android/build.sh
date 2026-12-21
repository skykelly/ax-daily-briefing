set -eu
sdk="$ANDROID_HOME"
jar="$sdk/platforms/android-35/android.jar"
export PATH="$sdk/build-tools/35.0.0:$PATH"
if ! test -f "$jar" || ! test -x "$sdk/build-tools/35.0.0/d8"; then
  "$sdk/cmdline-tools/latest/bin/sdkmanager" 'platforms;android-35' 'build-tools;35.0.0'
fi
mkdir -p out
javac --release 8 -cp "$jar" -d out android/*.java
d8 --min-api 29 --lib "$jar" --output out out/kr/ax/radio/*.class
aapt2 link -I "$jar" --manifest android/AndroidManifest.xml -o base.apk
(cd out && zip -q ../base.apk classes.dex)
zipalign -f 4 base.apk aligned.apk
keytool -genkeypair -keystore out/test.p12 -storepass android -alias ax -dname CN=AX -keyalg RSA -validity 3650
apksigner sign --ks out/test.p12 --ks-pass pass:android --out AX.apk aligned.apk
apksigner verify --print-certs AX.apk
sha256sum AX.apk
