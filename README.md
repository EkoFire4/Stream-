# Stream+

Android TV app that combines an IPTV player with live sports scores.

- IPTV: loads an M3U/M3U8 playlist you supply and plays it with Media3 (HLS and DASH).
- Sports: live scores from ESPN's unofficial scoreboard JSON (Premier League, NFL, NBA by default).
- Built with Kotlin and Jetpack Compose for TV.

Stream+ ships no channels or streams. You provide your own playlist and are responsible for having the rights to what it points at.

## Getting the APK

Every push to `main` builds a debug APK in GitHub Actions.

1. Open the repo's **Actions** tab and pick the latest run, then download the `StreamPlus-debug-apk` artifact.
2. Tag a release (`git tag v0.1.0 && git push --tags`) and the APK is attached to the release page instead.
3. Sideload it onto your TV, for example with the Downloader app or `adb install StreamPlus-debug.apk`.

## Roadmap

- [x] Project skeleton, CI build, M3U parsing, ESPN scoreboard, basic player
- [ ] XMLTV EPG and a channel guide grid
- [ ] Match live games to channels by EPG listing ("what's on now")
- [ ] Stremio addon support (catalog, meta, stream)
- [ ] Standings and team form
- [ ] Settings screen for leagues, favourites and multiple playlists
- [ ] TV banner and app icon

## Notes

ESPN's endpoints are undocumented and can change or break without notice, and ESPN's terms restrict commercial use and redistribution. Keep this for personal use.
