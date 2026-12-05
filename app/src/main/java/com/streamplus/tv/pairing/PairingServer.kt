package com.streamplus.tv.pairing

import com.streamplus.tv.data.AppSettings
import com.streamplus.tv.iptv.XtreamLogin
import com.streamplus.tv.sports.League
import fi.iki.elonen.NanoHTTPD
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * A tiny web server that runs on the TV while the app is open. The QR code on
 * screen points at it, so a phone on the same Wi-Fi can fill in links with a
 * proper keyboard instead of the TV remote.
 */
class PairingServer(
    port: Int,
    private val currentSettings: () -> AppSettings,
    private val onUpdate: (AppSettings) -> Unit,
    private val exportBackup: () -> String = { "" },
    private val onRestore: (String) -> String? = { null },
) : NanoHTTPD(port) {

    val token: String = (1..6).map { "abcdefghjkmnpqrstuvwxyz23456789".random() }.joinToString("")

    override fun serve(session: IHTTPSession): Response {
        return runCatching {
            val files = HashMap<String, String>()
            if (session.method == Method.POST) session.parseBody(files)
            val params = session.parameters
            if (params["k"]?.firstOrNull() != token) {
                return@runCatching newFixedLengthResponse(
                    Response.Status.FORBIDDEN,
                    "text/plain",
                    "Scan the QR code on your TV again.",
                )
            }
            if (session.uri == "/backup" && session.method == Method.GET) {
                val name = "sportiva-backup-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()) + ".json"
                return@runCatching newFixedLengthResponse(Response.Status.OK, "application/json", exportBackup()).also {
                    it.addHeader("Content-Disposition", "attachment; filename=\"$name\"")
                }
            }
            if (session.uri == "/restore" && session.method == Method.POST) {
                val path = files["backup"]
                val text = path?.let { runCatching { java.io.File(it).readText() }.getOrNull() }.orEmpty()
                val error = if (text.isEmpty()) "Choose a backup file first." else onRestore(text)
                return@runCatching html(if (error == null) restoredPage() else restoreFailedPage(error))
            }
            if (session.method == Method.POST) {
                onUpdate(merge(currentSettings(), params))
                html(donePage())
            } else {
                html(formPage(currentSettings()))
            }
        }.getOrElse {
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", "Something went wrong. Try again.")
        }
    }

    private fun merge(old: AppSettings, p: Map<String, List<String>>): AppSettings {
        fun value(name: String): String? = p[name]?.firstOrNull()
        fun lines(name: String): List<String>? =
            value(name)?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }
        return old.copy(
            playlistUrl = value("playlist")?.trim() ?: old.playlistUrl,
            extraPlaylists = lines("playlists_extra") ?: old.extraPlaylists,
            stalkerPortals = lines("stalker_portals") ?: old.stalkerPortals,
            xtreamLogins = lines("xtream_logins")
                ?.mapNotNull { line -> XtreamLogin.parse(line)?.let(XtreamLogin::toLine) }
                ?: old.xtreamLogins,
            epgUrl = value("epg")?.trim() ?: old.epgUrl,
            tmdbKey = value("tmdb")?.trim() ?: old.tmdbKey,
            favoriteTeams = value("teams")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
                ?: old.favoriteTeams,
            addons = lines("addons") ?: old.addons,
            plugins = lines("plugins") ?: old.plugins,
            leagues = if (value("leagues_present") != null) p["league"].orEmpty().toSet() else old.leagues,
        )
    }

    private fun html(body: String): Response =
        newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", body)

    private fun esc(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun page(content: String): String = """
        <!doctype html><html><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Sportiva</title>
        <style>
        body{margin:0;background:#07090d;color:#f2f4f8;font-family:-apple-system,system-ui,sans-serif;padding:24px;max-width:560px;margin:auto}
        h2{font-size:20px;margin:36px 0 4px}h1{font-size:28px;margin:8px 0 4px}h1 span{color:#f5c76b}
        p{color:#9aa3b2;line-height:1.5}
        label{display:block;margin:20px 0 6px;font-size:14px;color:#9aa3b2}
        input[type=text],input[type=url],textarea{width:100%;box-sizing:border-box;background:#1b2230;border:1px solid #232a36;border-radius:12px;color:#f2f4f8;padding:14px;font-size:16px}
        textarea{min-height:90px}
        .chips label{display:inline-block;margin:6px 8px 0 0;background:#1b2230;border-radius:999px;padding:10px 16px;color:#f2f4f8}
        button{margin-top:28px;width:100%;background:#f5c76b;color:#1a1405;border:0;border-radius:999px;padding:16px;font-size:17px;font-weight:600}
        </style></head><body>$content</body></html>
    """.trimIndent()

    private fun formPage(s: AppSettings): String {
        val chips = League.values().joinToString("") { league ->
            val checked = if (league.name in s.leagues) "checked" else ""
            """<label><input type="checkbox" name="league" value="${league.name}" $checked> ${esc(league.label)}</label>"""
        }
        return page(
            """
            <h1>Sportiva<span>.</span></h1>
            <p>Send your links to the TV. Leave a field as it is to keep it.</p>
            <form method="post" action="/?k=$token">
            <label>M3U playlist URL</label>
            <input type="url" name="playlist" value="${esc(s.playlistUrl)}" placeholder="https://example.com/playlist.m3u">
            <label>More playlist links, one per line</label>
            <textarea name="playlists_extra" placeholder="https://example.com/another.m3u">${esc(s.extraPlaylists.joinToString("\n"))}</textarea>
            <label>Stalker portals, one per line: portal address, a space, then your MAC</label>
            <textarea name="stalker_portals" placeholder="http://portal.example.com/c/ 00:1A:79:12:34:56">${esc(s.stalkerPortals.joinToString("\n"))}</textarea>
            <label>Xtream logins, one per line: server, username, password, separated by spaces</label>
            <textarea name="xtream_logins" placeholder="http://server.example.com:8080 username password">${esc(s.xtreamLogins.joinToString("\n"))}</textarea>
            <label>Guide (XMLTV) URL</label>
            <input type="url" name="epg" value="${esc(s.epgUrl)}" placeholder="https://example.com/guide.xml">
            <label>TMDB API key (movies and series)</label>
            <input type="text" name="tmdb" value="${esc(s.tmdbKey)}" placeholder="Paste your key">
            <label>Addon links, one per line</label>
            <textarea name="addons" placeholder="https://addon.example.com/manifest.json">${esc(s.addons.joinToString("\n"))}</textarea>
            <label>Plugin links, one per line</label>
            <textarea name="plugins" placeholder="https://plugin.example.com/plugin.json">${esc(s.plugins.joinToString("\n"))}</textarea>
            <label>My teams, separated by commas</label>
            <input type="text" name="teams" value="${esc(s.favoriteTeams.joinToString(", "))}" placeholder="Arsenal, Lakers, Chiefs">
            <label>Leagues to follow</label>
            <div class="chips">$chips</div>
            <input type="hidden" name="leagues_present" value="1">
            <button type="submit">Send to TV</button>
            </form>
            <h2>Backup</h2>
            <p>Save your setup to this phone, or put it back on a new TV. The file holds your playlist logins, so keep it private.</p>
            <form method="get" action="/backup"><input type="hidden" name="k" value="$token"><button type="submit">Download backup</button></form>
            <form method="post" action="/restore?k=$token" enctype="multipart/form-data">
            <label>Restore from a backup file (replaces your current setup)</label>
            <input type="file" name="backup" accept=".json,application/json">
            <button type="submit">Restore on TV</button>
            </form>
            """.trimIndent()
        )
    }

    private fun restoredPage(): String = page(
        """
        <h1>Restored to your <span>TV</span></h1>
        <p>Your setup is back and the app is reloading. You can close this page.</p>
        """.trimIndent()
    )

    private fun restoreFailedPage(error: String): String = page(
        """
        <h1>Couldn't <span>restore</span></h1>
        <p>${esc(error)}</p>
        <p>Nothing on your TV was changed. Go back and try another file.</p>
        """.trimIndent()
    )

    private fun donePage(): String = page(
        """
        <h1>Sent to your <span>TV</span></h1>
        <p>Your changes are live. You can close this page.</p>
        """.trimIndent()
    )

    companion object {
        fun localIp(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { !it.isLoopbackAddress && it is Inet4Address && it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()
    }
}
