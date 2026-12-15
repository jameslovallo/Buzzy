# Buzzy

Buzzy is an Android notification companion built with Kotlin, Jetpack Compose, and Material 3. It embeds the Buttplug Rust in-process client/server and `btleplug` Android BLE backend, so Bluetooth scanning and device control happen on the phone without a separate Intiface server.

## Build prerequisites

- Android Studio with Android SDK Platform 37 and Android NDK 28.2.13676358.
- JDK 17 or newer.
- Rust stable, the Android Rust targets (`aarch64-linux-android`, `armv7-linux-androideabi`, and `x86_64-linux-android`), and `cargo-ndk` (`cargo install cargo-ndk`).
- Android SDK environment variable `ANDROID_HOME` or `ANDROID_SDK_ROOT` set for `cargo-ndk`.

The Gradle wrapper uses Gradle 9.9.2. The native build compiles Buttplug and btleplug for arm64, 32-bit ARM, and x86_64 and extracts btleplug's JNI support classes from Cargo's downloaded crate source. Open the project in Android Studio and assemble a debug APK using the Windows Gradle wrapper.

## GitHub Actions and signing

The `Build and Release Buzzy` workflow runs unit tests and builds debug and signed release APKs. Configure the repository secrets `RELEASE_KEYSTORE_BASE64` (base64-encoded JKS upload keystore with alias `upload`), `STORE_PASSWORD`, and `KEY_PASSWORD` for signed builds. Successful builds upload both APKs; pushes to `main` or `master` also publish a versioned GitHub release and increment `version.properties` for the next build.

## Permissions and privacy

Android requires the user to enable notification access from system settings; there is no runtime dialog for `NotificationListenerService`. Buzzy provides a direct settings link and requests nearby-device and notification-posting runtime permissions at first launch. Notification contents remain on-device. Newly seen apps and sender labels are recorded locally to let the user create explicit rules; every rule starts disabled.

The connected-device foreground service keeps the embedded engine active while scanning or connected. Stop the service from the app to disconnect devices and stop background monitoring.

## Patterns

Pulse, Wave, Fireworks, and Earthquake are built-in, bounded four-second vibration patterns defined by timestamped positions. The app interpolates between their local action points; the patterns are not copied vendor firmware or a claim of exact preset parity. No notification is sent to a device unless its app or sender rule is explicitly enabled.

## Native libraries

The app links the BSD-licensed Buttplug Rust in-process engine and the `btleplug` Rust BLE library. See upstream licenses and documentation at [buttplug.io](https://buttplug.io/) and [deviceplug/btleplug](https://github.com/deviceplug/btleplug).