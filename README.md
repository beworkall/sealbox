# Sealbox

*Built by Ayyaz — [beworkall](https://github.com/beworkall)*

An offline media vault for Android. Photos, videos, documents, anything — encrypted
with AES-256-GCM under a key the phone's secure element will not release, and stored
where nothing else on the device can read them.

**No internet permission. No ads. No accounts. No analytics.** The manifest has no
`android.permission.INTERNET` line, which means the operating system itself blocks
every network call this app could ever attempt. That is not a promise in a privacy
policy — it is enforced by the kernel, and you can verify it in thirty seconds by
reading `app/src/main/AndroidManifest.xml`.

---
## Download It Directly

## [⬇ Download the APK](https://github.com/beworkall/sealbox/releases/latest)

## Build it

**In Android Studio (easiest)**

1. Open the project folder. Studio downloads the Gradle wrapper and SDK bits on first sync.
2. Run, or `Build → Build Bundle(s) / APK(s) → Build APK(s)`.
3. APK lands in `app/build/outputs/apk/debug/`.

**From the command line**

```bash
# once, to create the wrapper (Android Studio does this for you)
gradle wrapper --gradle-version 8.11.1

./gradlew assembleDebug        # Linux / macOS
gradlew.bat assembleDebug      # Windows
```

Needs JDK 17 and the Android SDK (compileSdk 35).

**From GitHub, without installing anything**

Every push builds a debug APK and attaches it to the workflow run. That job also fails
the build if anyone ever adds the INTERNET permission, so the app's central claim is
checked on every commit rather than trusted.

To cut a signed release, add four repository secrets — `KEYSTORE_BASE64`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` — then push a tag:

```bash
keytool -genkey -v -keystore keystore.jks -keyalg RSA -keysize 4096 \
  -validity 10000 -alias sealbox
base64 -w0 keystore.jks    # paste into the KEYSTORE_BASE64 secret

git tag v1.1.1
git push origin v1.1.1
```

The release workflow builds, signs, publishes a GitHub Release with the APK attached,
and deletes the keystore from the runner. **Keep `keystore.jks` off the repo** — losing
it means you can never ship an update that installs over an existing copy.

---

## What is in here

### First run

Choose a lock → create it → auto-open preference → fingerprint → panic PIN → decoy.

The three lock types are enforced at these strengths, all in
`ui/components/LockInputs.kt` and `PatternLock.kt` if you want to change them:

| Lock | Rule |
|---|---|
| Pattern | at least 5 dots, drawn twice |
| PIN | at least 6 digits |
| Password | at least 8 characters with upper, lower, digit and symbol |
| Fingerprint | optional, added on top of one of the above |

"Open on last character" skips the confirm button. It waits for a short pause in
typing rather than firing on a fixed length, because storing how long your PIN is
would be a free hint to anyone who dumps the config.

### Decoy lock

A second secret **of the same kind as your real one** — a decoy pattern if you use a
pattern, a decoy password if you use a password. Enter it instead of your real one and
the vault opens — empty. It stays empty for 24 hours no matter who tries or how many times. Your real
password ends the blackout immediately. Nothing on screen differs from a vault that
genuinely has no files in it, including the add button, which still appears and still
fails the way a corrupt file would.

### Encryption

- Master key: 256 random bits, generated on device, never derived from your password.
- Password key: PBKDF2-HMAC-SHA512, 210,000 iterations, unique salt.
- The master key is sealed by the password key, and that envelope is sealed **again**
  by a non-exportable AES key in the Android Keystore, StrongBox where the hardware
  has it. Copying the data off the phone gets you something that cannot be attacked
  offline at all — the attacker needs your password *and* that specific chip.
- Every file gets its own random key, encrypted with the master key.
- File contents: chunked AES-256-GCM, 64 KB per chunk, unique IV per chunk, chunk
  index bound in as associated data so chunks cannot be reordered or transplanted.
- Wrong password fails as a GCM tag mismatch. There is no "is this correct" flag
  anywhere to patch.

### What happens to a file when you lock it

Nothing recognisable survives. The on-disk name becomes 32 random hex characters with
no extension, the size is padded by a random amount so it does not match the original,
and the file's timestamp is rewritten to a random point in the past. The real name,
type, size and date live inside the encrypted metadata blob. Dump the database without
the key and you get a list of random ids.

### Viewing

Images decode in memory. **Video and audio play directly from the encrypted container**
— `files/EncryptedDataSource.kt` feeds ExoPlayer one decrypted chunk at a time, and
seeking works because the container is chunk-addressable. No temporary plaintext file
is written for playback, ever.

Formats the vault cannot render get "Open with another app" or "Save a copy". Both
create plaintext the vault no longer controls; the temporary copy is shredded the
moment the vault locks. The UI says so plainly rather than pretending otherwise.

### Hiding the app

Six bundled disguises — Sealbox, Calculator, Notes, Clock, System Service, Battery Care.
Picking one swaps which launcher alias is enabled, changing the icon and name on the
home screen.

**A real constraint worth knowing:** Android only lets an app present icons that are
compiled into its own APK. Nothing can download an arbitrary icon at runtime and become
it — that is a platform rule, not a limitation of this code. So the disguises are a
bundled set of look-alikes rather than copies of any real company's artwork, which also
keeps the app publishable. Add more by adding an `activity-alias` in the manifest, a
mipmap, and an entry in `DisguiseManager.ALL`.

### Cover screen

With the cover on, the app opens as whatever it is disguised as — calculator, clock,
notes, system service, or battery care. Each one does something real; a fake screen
that does nothing fails the first test any curious person applies, which is to press
a button.

The way through is a **1.4 second hold** on one element per cover — the answer display,
the clock face, your chosen note, the version row, the battery ring. That is nearly
three times Android's normal long-press threshold, so the copy-text reflex never trips
it, and a swipe across the element cancels it. The phone buzzes once when it opens.

Setup walks through this and **makes you practise the gesture before the cover can be
switched on**, because a cover you cannot open looks identical to one that is working.
Settings → Under pressure → Show tutorial replays it whenever you change disguise.

### Locking behaviour

- Locks when the app leaves the screen, including the recents switcher.
- Locks after 40 seconds without a touch (adjustable, 0–300).
- `FLAG_SECURE` blocks screenshots, screen recording, and the recents thumbnail.
- Wrong attempts escalate: 5 wrong costs a minute, 10 costs the better part of an hour.
- Optional self-erase after N failures, which destroys the hardware key first so an
  interrupted wipe still leaves mathematically dead data.
- Refuses to unlock at all while a debugger is attached.

---

## Please read THREAT_MODEL.md

It says what this app does **not** protect against. A vault that oversells itself is
worse than no vault, because people take risks based on what they think they have.

---

## Project layout

```
app/src/main/java/com/beworkall/medialocker/
├── crypto/          key derivation, keystore wrapping, container format, shredding
├── data/            Room entities, DAO, encrypted config store
├── files/           import/export, thumbnails, ExoPlayer encrypted source
├── security/        session and key lifetime, lock guard, tamper checks, disguises
├── ui/              screens, components, theme
└── vm/              view models
```

Start with `crypto/StreamCipher.kt` and `security/Session.kt` — everything else is
plumbing around those two.

## License

MIT. If you would rather forks stayed open, swap in GPL-3.0 before publishing —
for a privacy tool there is a decent argument for it.
