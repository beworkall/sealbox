<div align="center">

# 🔒 Sealbox

**An offline media vault for Android that cannot phone home — because it physically can't.**

*Built by Ayyaz — [beworkall](https://github.com/beworkall)*

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![No Internet Permission](https://img.shields.io/badge/internet%20permission-NONE-brightgreen)](app/src/main/AndroidManifest.xml)
[![Encryption](https://img.shields.io/badge/encryption-AES--256--GCM-5B8CFF)](THREAT_MODEL.md)
[![Platform](https://img.shields.io/badge/platform-Android-3DDC84)](#)

### [⬇️ Download the latest APK](https://github.com/beworkall/sealbox/releases/latest)

</div>

---

Photos, videos, documents, anything — encrypted with AES-256-GCM under a key the phone's
secure element will not release, and stored where nothing else on the device can read them.

**No internet permission. No ads. No accounts. No analytics.** The manifest has no
`android.permission.INTERNET` line, which means the operating system itself blocks every
network call this app could ever attempt. That is not a promise in a privacy policy — it is
enforced by the kernel, and you can verify it in thirty seconds by reading
[`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml).

## At a glance

| | |
|---|---|
| 🔐 **Encryption** | AES-256-GCM, per-file keys, Android Keystore / StrongBox sealed |
| 🎭 **Decoy vault** | A second password opens a genuinely empty vault — 24h lockout either way |
| 🥸 **App disguise** | 6 bundled covers (Calculator, Notes, Clock, System Service, Battery Care) |
| 🎬 **Encrypted playback** | Video/audio stream straight from the encrypted container — no plaintext temp file |
| 🧯 **Tamper response** | Wrong-attempt lockouts, optional self-erase, refuses to run under a debugger |
| 📡 **Network access** | None. Not "disabled" — not present in the manifest at all |

## First run

Choose a lock → create it → auto-open preference → fingerprint → panic PIN → decoy.

| Lock | Rule |
|---|---|
| Pattern | at least 5 dots, drawn twice |
| PIN | at least 6 digits |
| Password | at least 8 characters with upper, lower, digit and symbol |
| Fingerprint | optional, added on top of one of the above |

"Open on last character" skips the confirm button. It waits for a short pause in typing
rather than firing on a fixed length, because storing how long your PIN is would be a free
hint to anyone who dumps the config.

## Decoy lock

A second secret **of the same kind as your real one** — a decoy pattern if you use a
pattern, a decoy password if you use a password. Enter it instead of your real one and
the vault opens — empty. It stays empty for 24 hours no matter who tries or how many
times. Your real password ends the blackout immediately. Nothing on screen differs from
a vault that genuinely has no files in it, including the add button, which still
appears and still fails the way a corrupt file would.

## Encryption

- **Master key**: 256 random bits, generated on device, never derived from your password.
- **Password key**: PBKDF2-HMAC-SHA512, 210,000 iterations, unique salt.
- The master key is sealed by the password key, and that envelope is sealed **again** by
  a non-exportable AES key in the Android Keystore — StrongBox where the hardware has it.
  Copying the data off the phone gets you something that cannot be attacked offline at
  all: the attacker needs your password *and* that specific chip.
- Every file gets its own random key, encrypted with the master key.
- File contents: chunked AES-256-GCM, 64 KB per chunk, unique IV per chunk, chunk index
  bound in as associated data so chunks cannot be reordered or transplanted.
- Wrong password fails as a GCM tag mismatch. There is no "is this correct" flag anywhere
  to patch.

## What happens to a file when you lock it

Nothing recognisable survives. The on-disk name becomes 32 random hex characters with
no extension, the size is padded by a random amount so it does not match the original,
and the file's timestamp is rewritten to a random point in the past. The real name, type,
size and date live inside the encrypted metadata blob. Dump the database without the key
and you get a list of random ids.

## Viewing

Images decode in memory. **Video and audio play directly from the encrypted container** —
`files/EncryptedDataSource.kt` feeds ExoPlayer one decrypted chunk at a time, and seeking
works because the container is chunk-addressable. No temporary plaintext file is written
for playback, ever.

Formats the vault cannot render get "Open with another app" or "Save a copy." Both create
plaintext the vault no longer controls; the temporary copy is shredded the moment the
vault locks. The UI says so plainly rather than pretending otherwise.

## Hiding the app

Six bundled disguises — Sealbox, Calculator, Notes, Clock, System Service, Battery Care.
Picking one swaps which launcher alias is enabled, changing the icon and name on the home
screen.

**A real constraint worth knowing:** Android only lets an app present icons that are
compiled into its own APK. Nothing can download an arbitrary icon at runtime and become
it — that is a platform rule, not a limitation of this code. So the disguises are a
bundled set of look-alikes rather than copies of any real company's artwork, which also
keeps the app publishable. Add more by adding an `activity-alias` in the manifest, a
mipmap, and an entry in `DisguiseManager.ALL`.

## Cover screen

With the cover on, the app opens as whatever it is disguised as — calculator, clock,
notes, system service, or battery care. Each one does something real; a fake screen that
does nothing fails the first test any curious person applies, which is to press a button.

The way through is a **1.4 second hold** on one element per cover — the answer display,
the clock face, your chosen note, the version row, the battery ring. That is nearly three
times Android's normal long-press threshold, so the copy-text reflex never trips it, and
a swipe across the element cancels it. The phone buzzes once when it opens.

Setup walks through this and **makes you practise the gesture before the cover can be
switched on**, because a cover you cannot open looks identical to one that is working.
Settings → Under pressure → Show tutorial replays it whenever you change disguise.

## Locking behaviour

- Locks when the app leaves the screen, including the recents switcher.
- Locks after 40 seconds without a touch (adjustable, 0–300).
- `FLAG_SECURE` blocks screenshots, screen recording, and the recents thumbnail.
- Wrong attempts escalate: 5 wrong costs a minute, 10 costs the better part of an hour.
- Optional self-erase after N failures, which destroys the hardware key first so an
  interrupted wipe still leaves mathematically dead data.
- Refuses to unlock at all while a debugger is attached.

## ⚠️ Please read THREAT_MODEL.md

It says what this app does **not** protect against. A vault that oversells itself is
worse than no vault, because people take risks based on what they think they have.

## Install

Go to [**Releases**](https://github.com/beworkall/sealbox/releases/latest), download the
APK, and install it — Android may ask you to allow installs from this source once, which
is normal for any app outside the Play Store.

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

MIT. If you would rather forks stayed open, swap in GPL-3.0 before publishing — for a
privacy tool there is a decent argument for it.

---

<div align="center">
<sub>No telemetry. No tracking. No exceptions. Star it if you trust it with your files 🔒</sub>
</div>
