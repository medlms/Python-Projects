# Getting Symbolism onto a phone

The app is a small web server, so a phone reaches it through a browser and then
keeps it as a home-screen app. There are three routes. Pick by what you have.

> **The app is on the branch `claude/symbolism-app-expansion-kk5dd5`, not on
> `main`.** Every command below checks it out. Merge the branch into `main` and
> you can drop the branch name from all of them.

Once it is open in the phone browser, the last step is the same everywhere:

- **iPhone (Safari):** Share button → **Add to Home Screen**.
- **Android (Chrome):** ⋮ menu → **Install app**, or **Add to Home Screen**.

It then launches full-screen with its own icon, no address bar, and long-presses
give shortcuts straight to a tarot draw, a coin cast, the journal, and the hour.

---

## A. Phone only, nothing else — run it on the phone itself

No computer, no account, no network. The app runs on the phone and talks to
itself. This is the most private option: nothing ever leaves the handset.

### Android — Termux

1. Install **Termux** from [F-Droid](https://f-droid.org/packages/com.termux/).
   Use F-Droid, not the Play Store — the Play version is abandoned and breaks.
2. Open Termux and run:

   ```sh
   pkg update && pkg install python git
   git clone -b claude/symbolism-app-expansion-kk5dd5 \
       https://github.com/medlms/Python-Projects
   cd Python-Projects
   python symbolism/app.py
   ```

   The `-b` matters. The app lives on that branch; a plain `git clone` fetches
   `main`, which does not have it yet, and nothing will run.

3. Open Chrome on the same phone and go to **http://127.0.0.1:8733**.
4. Install it to the home screen as above.

Because this is `localhost`, the browser treats it as a secure context, so the
service worker registers and the shell is cached. Termux has to be running for
the app to answer; `pkg install termux-services` will keep it alive in the
background if you want it always on.

### iPhone — a-Shell

1. Install **a-Shell** (free, App Store). It ships a real Python.
2. In a-Shell:

   ```sh
   lg2 clone https://github.com/medlms/Python-Projects
   cd Python-Projects
   lg2 checkout claude/symbolism-app-expansion-kk5dd5
   python3 symbolism/app.py
   ```

   (`lg2` is a-Shell's built-in git. If it is missing, download the branch zip
   in Safari and use `unzip` instead — the branch matters: `main` does not have
   the app yet.)
3. Open Safari on **http://127.0.0.1:8733** and add to the home screen.

iOS suspends backgrounded apps, so a-Shell must stay in the foreground or be
reopened before use. It works, but it is the fussier of the two.

---

## B. A computer on the same wi-fi

Best if you have a laptop you can leave running. On the computer:

```sh
python3 symbolism/app.py --lan
```

It prints the address to use, something like `http://192.168.1.42:8733`. Type
that into the phone browser and add it to the home screen.

The computer must be awake and on the same network. Over plain HTTP the service
worker will not register — iOS still gives a proper full-screen app, Android
gives a home-screen shortcut.

---

## C. Put it on the internet

Then it works from anywhere with no computer running. A `Dockerfile` is included,
so any host that takes a container will run it — Fly.io, Render, Railway, a small
VPS.

**Read this first.** Deployed publicly, your journal is on the open internet.
Dreams are not something to leave unauthenticated. Set a password:

```sh
SYMBOLISM_PASSWORD=somethinglong python3 symbolism/app.py --lan
```

With that set, the app asks for a password before anything loads. Without it,
the app refuses to bind to a public interface unless you also pass
`--i-know-this-is-public`, which exists to make the choice deliberate.

Also note the database lives in the container. On hosts with ephemeral disks a
redeploy wipes your journal unless you attach a persistent volume — mount one at
`/data` and set `SYMBOLISM_DB=/data/symbolism.db`.

---

## Which to pick

| | Works offline | Private | Needs a computer | Fuss |
|---|---|---|---|---|
| **A. On the phone** | yes | completely | no | medium, one-time |
| **B. Over wi-fi** | at home only | completely | yes, awake | low |
| **C. Hosted** | no | needs a password | no | medium |

For a phone-only setup on Android, **A** is the one worth the twenty minutes.
