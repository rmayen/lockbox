# lockbox

A desktop password vault in Java and JavaFX. It keeps logins in one encrypted file on your computer and never uses the network.

This is a learning project. It has had no independent security review and should not replace an established password manager.

![The vault screen with invented entries](docs/screenshot.png)

## What it does

- Creates, opens and locks an encrypted vault file.
- Adds, edits, deletes and searches entries with a title, username, password, website and notes. Search does not look at passwords.
- Generates random passwords with a chosen length and kinds of characters.
- Hides passwords until you ask to see them.
- Clears a copied username or password from the clipboard after 20 seconds, or when the vault locks or the app closes, unless something else was copied since.
- Locks after 5 minutes without activity. Text in an unsaved form is lost when that happens.

Shortcuts, with Cmd on a Mac and Ctrl elsewhere: F search, N new entry, E edit, S save, L lock, Shift+C copy password. Down moves from the search box to the list, and Escape cancels.

## Run

You need JDK 21 or newer. The Maven wrapper downloads everything else.

```
./mvnw javafx:run
```

On recent JDKs, JavaFX 21 prints warnings about native access and `sun.misc.Unsafe`. They are harmless for now.

## Test

```
./mvnw test
```

The interface tests drive the real screens through TestFX, but JavaFX draws into memory (the Monocle headless platform), so no window opens. They use a replacement clipboard and never touch the real one. The file chooser is the operating system's own dialog and is not tested.

`./mvnw test -Dtest=ScreenshotMaker` redraws the screenshot.

## File format

Numbers are big-endian.

| Offset | Size | Field |
| --- | --- | --- |
| 0 | 7 | `LOCKBOX` |
| 7 | 1 | format version, 1 |
| 8 | 4 | Argon2id memory in KiB |
| 12 | 4 | Argon2id iterations |
| 16 | 4 | Argon2id parallelism |
| 20 | 16 | salt |
| 36 | 12 | AES-GCM nonce |
| 48 | rest | encrypted entries, then the 16-byte tag |

The master password is normalised to Unicode NFC and encoded as UTF-8 before key derivation, so an accented letter gives the same key however it was typed.

The first 48 bytes are not secret, but they are authenticated as additional data, so changing any of them makes the file fail to open.

## Design decisions

- **Standard cryptography only.** Argon2id from Bouncy Castle turns the master password into a 256-bit key, and AES-256-GCM from the JDK encrypts the entries. New vaults use 64 MiB, 3 passes and 4 lanes, the second recommended option in RFC 9106.
- **The file is not trusted.** The KDF settings have to be read before anything can be verified, so they are checked against fixed limits first (at most 256 MiB and 10 passes). Files over 16 MiB are refused.
- **A fresh nonce for every save.** The salt, and so the key, stays the same for the life of a vault. GCM is only safe if a key and nonce are never used together twice, so each save picks a new random nonce.
- **One message for every failed unlock.** GCM cannot say whether the password was wrong or the file was changed, so the app does not guess.
- **Saves replace the whole file in one step.** The new version goes to a temporary file in the same folder, is forced to disk, and is then moved over the old one atomically. If the folder cannot do that, the save fails and the old vault stays. Files are created readable only by the owner on systems with POSIX permissions.
- **Changes on disk are noticed.** If the file is not the one last read or written, the app asks before replacing it. If the file is gone, it says so and offers to write it again.
- **Entries change in memory only after they are saved.** What the list shows is always what is in the file.
- **The logic does not depend on JavaFX.** The `crypto`, `vault` and `logic` packages can be tested without a window. Key derivation and file work run on one background thread.

## Limitations

- Secrets cannot be wiped from memory reliably in Java. The app overwrites the arrays it creates for the key, the master password and the unencrypted entries. It cannot overwrite strings, which is how JavaFX text fields and the entries themselves are held, or copies made inside the JDK, Bouncy Castle and the garbage collector. A memory dump taken after locking can still contain passwords.
- It does not protect against malware or anyone else who controls your account while the vault is open.
- A clipboard manager or a clipboard shared between devices may keep a copied password after it is cleared here. Text you copy yourself from a form with the system shortcut is not cleared.
- If the vault file was deleted while the vault was open, auto-lock still locks, and entries that were not written again are lost.
- The master password cannot be changed or recovered.
- The check for changes on disk happens just before the save, so two programs saving at the same moment can still overwrite each other.
- An older copy of the vault file put back in place is not detected when you open it.
- There is no sync, import, export, browser integration or installer.
- The interface has been run on macOS and Linux. Windows is untested, and there the vault file gets the folder's default permissions.

## License

MIT
