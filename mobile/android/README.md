# The Android host

**Nothing here has been compiled.** There is no Android SDK or NDK in the
environment this was written in. Every line is unverified, and the one defect
that proves it was a call passing a boolean where the boundary takes an integer,
which means this could not have built at all until it was found by reading.

What is here is now meant to build and to run, rather than only to be read: the
resources AGP needs exist, the launcher has an icon, the one screen does
something when you open it, and a sweep can be started by hand instead of
waiting for the system to feel like it. Whether it does build is the first thing
to find out on a machine with a toolchain.

What the host is responsible for, and why each piece is where it is, is in
[`../README.md`](../README.md). In short: the user grants one folder through the
Storage Access Framework, `WorkManager` wakes a worker on a schedule, and the
worker walks the folder's documents through the Rust runner one at a time. The
runner holds every decision; the host holds every byte.

## What is here, and what is still missing

Present and internally consistent: the manifest, the Gradle files, the
WorkManager schedule, the folder-grant and profile handling, the sweep loop with
the copy it writes aside before truncating a document, the notification, the
share path, the ProGuard rules the JNI entry points need, and the JNI
declarations on both sides. Every class the manifest names exists, every symbol
the Kotlin references is defined, and every resource either file or the manifest
asks for is in `res/`.

Enough of a screen to try it: a heading, a line saying what is granted and how
often it sweeps, and three buttons, built in code because what the settings
screen should look like is a question for a device. **Choose a folder** takes the
grant persistably and schedules the sweep; **Sweep now** enqueues one through the
same worker, which is the only way to see anything happen on a phone, since the
periodic one runs when the system allows; **Stop sweeping** gives the folders
back and cancels the work.

The standard profile, exactly as `fm-cli profile standard --save` writes it, is
bundled in `res/raw/standard_profile.toml` with the runner enabled, and copied
to `filesDir/profile.toml` on first run. Without it a sweep does nothing at all
and the app would look broken rather than careful. After that first write the
file belongs to the user.

Read "internally consistent" as "checked by eye", because that is all it is. It
was not even true until recently: the call into `Native.due` passed a boolean
where the boundary takes an integer, so the version published here for weeks
could not have compiled, and nothing in this environment can notice such a
thing. The Rust side is compiled and tested; everything in this directory is
read and reasoned about.

Still missing, and each is a real gap rather than a detail:

| Missing | Why it matters |
|---|---|
| The Gradle wrapper | Deliberately not committed: a wrapper jar is a binary blob in a repository whose argument is that you should be able to check what you run. Generate it with `gradle wrapper --gradle-version 8.11`. |
| Any settings UI | `MainActivity` pins the flow and not the layout. The layout is a product question to answer on a device. |
| The report in the share path | `ShareActivity` must show what it found before it writes, for the same reason the desktop window has two phases. The cleaning call is there; the screen is not. |
| A launcher icon and theme | Cosmetic, and the build will complain until they exist. |
| A foreground service | A camera roll of thousands will not finish inside a background worker's window. The runner resumes, but resuming forever is not shipping. |
| Any instrumented test | Nothing here has run. The Rust side has 32 tests; the Kotlin has none, because there is no device and no emulator. |
| A reproducible APK | The binaries are reproducible and checked by `tools/check-reproducible.sh`. The APK is a ZIP, so it has the same member-order and timestamp problem the engine fixes in OOXML, and nothing addresses it yet. |

## Building it, once there is a toolchain

```sh
# Once: the SDK, the NDK, a JDK 17 or newer, and Gradle to make the wrapper.
cargo install cargo-ndk
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
gradle wrapper                 # the version is pinned in gradle/wrapper/

# Every time:
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 \
    -o app/src/main/jniLibs build --release -p fm-runner
./gradlew assembleDebug        # release needs a keystore you do not have yet
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`assembleDebug` rather than `assembleRelease` for the first attempt: the release
build type turns on the shrinker and wants a signing config, and neither is what
you want to be debugging on day one.

The `fm-runner` crate builds as a `cdylib` for Android only; on every other
target it is an ordinary library and the JNI module is not compiled at all.

## The first things to find out on a real device

1. **How `WorkManager` actually behaves under Doze.** A six-hour period is a
   request, not a promise, and the real interval on a phone the user rarely
   opens is an empirical question.
2. **Whether a long sweep needs a foreground service.** A camera roll of
   thousands of photographs will not finish inside the window a background
   worker gets, and the alternative to a notification is being killed halfway
   every time. The runner is built to resume, but resuming forever is not
   shipping.
3. **Whether writing through a document URI preserves the entry.** Truncating
   and rewriting a document the user granted should keep its place in the
   gallery; it should be confirmed rather than assumed, because the failure mode
   is a photograph that disappears from the user's album.
