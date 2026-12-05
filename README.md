<p align="center"><img src="docs/banner-preview.png" alt="Sportiva" width="480"></p>

# Sportiva

An Android TV app that brings live TV, sports and movies together.

- **Live TV:** loads an M3U/M3U8 playlist you supply and plays it with Media3 (HLS and DASH). An XMLTV guide adds now-playing info.
- **Sports:** a cinematic dashboard with live scores, your teams, league networks and tables, using ESPN's unofficial JSON. Games are matched to channels in your playlist.
- **Movies and series:** trending and popular titles from TMDB, with trailers that start on their own.
- **Addons:** loads Stremio-compatible addons (catalogs, episodes, direct-link streams).
- **Setup from your phone:** scan the QR code on the TV to enter playlist, guide, addon and plugin links with a real keyboard.

Sportiva ships no channels or streams. You provide your own playlist and addons, and you're responsible for having the rights to what they point at.

## Getting the APK

Every push to `main` builds a debug APK in GitHub Actions.

1. Open the repo's **Actions** tab and pick the latest green run, then download the `StreamPlus-debug-apk` artifact.
2. Or tag a release (`git tag v0.3.0 && git push --tags`) and the APK is attached to the release page.
3. Sideload it onto your TV, for example with the Downloader app or `adb install StreamPlus-debug.apk`.

## Addons

Paste an addon's link in Settings (or send it from your phone). Sportiva reads its manifest, shows its catalogs on the Addons screen, and asks every addon that offers streams for the title you open.

Only streams that come as a direct web link can play. Torrent streams and external-app links are skipped, and the app tells you how many.

## Roadmap

- [x] Project skeleton, CI build, M3U parsing, ESPN scoreboard, player
- [x] Sidebar, sports dashboard, tables, networks, my teams
- [x] XMLTV guide and game-to-channel matching
- [x] TMDB movies and series with auto-playing trailers
- [x] QR pairing, Stremio addon loading, new branding
- [ ] Plugins
- [ ] Full guide grid
- [x] Multiple playlists and favourite channels
- [ ] Signed release builds

## Notes

ESPN's endpoints are undocumented and can change or break without notice, and ESPN's terms restrict commercial use and redistribution. Keep this for personal use.
