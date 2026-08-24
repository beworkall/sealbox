# Threat model

Read this before you trust the app with anything that matters. Every security tool
should be honest about its edges, and a vault that oversells itself is worse than no
vault at all — people take real risks based on what they believe they have.

## What this genuinely defends against

**Someone picking up your unlocked phone.** They see a calculator, or an app named
Battery Care, or a lock screen. The vault locks itself when the app leaves the screen
and after 40 seconds of no touching. This is the everyday case and the app handles it well.

**Someone who takes the phone and demands you open it.** The panic PIN opens an empty
vault and keeps it empty for 24 hours. Nothing distinguishes it from a vault that never
had anything in it.

**Someone who pulls the storage.** Files on disk are AES-256-GCM ciphertext with random
names, padded sizes and false timestamps. The key needed to read them is wrapped by a
key inside the phone's secure element that no API can export. A copy of `/data` taken
to a workstation is not attackable offline — the attacker needs the password *and* that
physical chip.

**Guessing.** PBKDF2-HMAC-SHA512 at 210,000 iterations makes each guess cost real time
on real hardware, and failed attempts escalate into long lockouts. Automated guessing
against a strong password is not practical.

**Other apps screenshotting you.** `FLAG_SECURE` stops screenshots, screen recording
and the recents thumbnail at the OS level.

**Cloud leaks.** Backup is disabled in the manifest. Nothing syncs, because nothing can:
there is no internet permission.

---

## What it does not defend against

Be clear-eyed about these.

### ADB cannot be blocked

No Android app can prevent adb from existing or refuse to be inspected by it. Any app
claiming otherwise is either wrong or relying on tricks that a single command defeats.

What this app does instead is make adb useless: pull the app's data directory and you
get encrypted containers plus a database of random ids. The plaintext is not there to
take. The app also detects when USB debugging is on and tells you, and it refuses to
unlock while a debugger is attached — but treat those as hygiene, not as a wall.

### Root defeats a lot of this

On a rooted device, another process with root can read this app's private directory and,
more importantly, can potentially read its memory **while the vault is open** — which is
exactly when the master key is in RAM. Encryption at rest does not help against an
attacker who is present while you are looking at your files. Do not keep a serious vault
on a rooted phone.

### A compromised OS or a screen recorder with system privileges

`FLAG_SECURE` is enforced by the window manager. A rooted or modified system can be made
to ignore it. Likewise a hardware camera pointed at the screen — no software defeats that.

### Anything you export

"Save a copy" and "Open with another app" write plaintext outside the vault. The staged
copy for sharing is shredded when the vault locks, but a copy you exported to Downloads
is a normal file with normal exposure. The app tells you this at the moment you do it.

### Secure deletion on flash storage is best-effort

Shredding overwrites, renames and unlinks. Flash controllers remap blocks, so an
overwrite is not a guarantee at the physical layer. The real protection is that the bytes
were never plaintext on disk and the per-file key is discarded — any remnant is
undecryptable ciphertext.

### A weak password

The whole construction rests on your password. Six digits that are your birth year is a
weak password no matter how good the cipher is. The app enforces minimums; it cannot
enforce imagination.

### Legal and physical coercion

The panic PIN handles a casual "unlock it, now". It is not designed for an adversary who
knows this app exists, knows it has a duress feature, and has time and leverage. If that
is your threat model, you need advice from someone qualified, not a README.

### Forgetting your password

There is no recovery. No email reset, no backup code, no support line — those would all
be doors. If you forget it, the files are gone. That is the cost of the design, and it
is the correct cost.

---

## Deliberate design decisions worth questioning

These are choices, not accidents. If you fork this, they are the interesting ones:

- **PBKDF2 rather than Argon2id.** PBKDF2 ships in the platform with no dependency.
  Argon2id is memory-hard and better against GPU rigs. The code is written against a
  single `Kdf` object so the swap is a one-file change; do it if you are willing to add
  a native dependency.
- **No SQLCipher.** The database holds only random ids and already-encrypted blobs, so
  encrypting it again protects nothing new and adds a large dependency.
- **Thumbnails decode per tile with no disk cache.** Slower scrolling, but an image
  loader's disk cache would write plaintext previews to storage — which would quietly
  undo the entire point.
- **The panic PIN is checked before the real key derivation.** It has to be, or the
  timing difference would be a tell.
- **Ghost mode keeps the add button.** Hiding it would be a tell.

## Reporting a problem

If you find a real weakness, open an issue describing it. This is a small open-source
project, not a funded security product — the code is short enough to read in an
afternoon, and reading it is the only trust model that actually works.
