# Custom Disc (Fabric, Minecraft 1.21.11)

* `/customdisc <youtube link>` gives a **YouTube Disc** (any link, any length, no OP, no cooldown).
  Put it in a jukebox: the audio plays positionally for everyone nearby.
* **MP3 Player** item: right-click -> paste a link -> Play. Plays privately while the item is anywhere in your inventory.

## Where to install
| Situation | Install on |
|---|---|
| Singleplayer | your client (needs Fabric API) |
| Multiplayer | the **server** AND every **player's client** (both need Fabric API) |

The server needs the mod for the items, command, recipe and jukebox tracking. Clients need it for textures, the GUI and all audio.
The **server does not need yt-dlp/ffmpeg**: audio is downloaded and played by each client.

## How the audio works
On first use the client downloads **yt-dlp** and (Windows/Linux) **ffmpeg** into `.minecraft/customdisc/bin`.
Audio is cached in `.minecraft/customdisc/cache`, so replays are instant. ffmpeg decodes it and it is played through Java Sound.
macOS: install ffmpeg yourself (`brew install ffmpeg`).

## Limitations (honest list)
* First play of a new link waits for the audio download (a few seconds, longer for very long videos).
* Audio uses Java Sound, not Minecraft's OpenAL engine. Master + Music/Jukebox volume sliders are respected, but it won't show up in the subtitles.
* Positional audio = distance fade (64 blocks) + left/right panning. No up/down 3D effect.
* YouTube changes often. If downloads fail, delete `.minecraft/customdisc/bin/yt-dlp*` to force a fresh copy.
  Some videos need a JavaScript runtime (e.g. Deno) installed for yt-dlp to see all formats.
* Age-restricted/private/region-locked videos cannot be played.
* Downloading YouTube audio may conflict with YouTube's Terms of Service. Use at your own risk.

## Build
Push to GitHub; the Actions workflow builds the jar. Locally: `gradle wrapper` then `./gradlew build`.
Textures can be regenerated with `python tools/generate_textures.py` (needs Pillow).
