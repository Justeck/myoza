#!/usr/bin/env bash
# Builds signed release APKs into dist/ (gitignored: builds made on the owner's machine include the personal seed).
set -e
export JAVA_HOME="${JAVA_HOME:-/c/Program Files/Android/Android Studio/jbr}"
./gradlew :core:domain:test assembleRelease --console=plain -q
V=$(grep -m1 'versionName' app/build.gradle.kts | sed -E 's/.*"(.*)".*/\1/')
mkdir -p dist
cp app/build/outputs/apk/release/app-arm64-v8a-release.apk "dist/Myoza-phone-$V.apk"
cp app/build/outputs/apk/release/app-x86_64-release.apk "dist/Myoza-phone-emulator-$V.apk"
cp wear/build/outputs/apk/release/wear-release.apk "dist/Myoza-watch-$V.apk"
( cd dist && sha256sum Myoza-*-$V.apk > SHA256SUMS-$V.txt )
ls -la dist
