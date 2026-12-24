package com.marcosbox.quattrino.sync

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/** `kind`: offline, auth, quota, remote. */
class SyncError(val kind: String, message: String) : Exception(message)

data class RemoteFile(val name: String, val version: String)

interface Remote {
    fun list(): List<RemoteFile>
    fun read(name: String): ByteArray
    fun write(name: String, data: ByteArray)
    fun remove(name: String)
}

class Reply(val status: Int, val body: ByteArray, val cookies: Map<String, String>) {
    val ok get() = status in 200..299
    fun json() = try { JSONObject(String(body, Charsets.UTF_8)) } catch (e: org.json.JSONException) { throw SyncError("remote", "Risposta non valida.") }
}

private const val MAX_REPLY = 25 * 1024 * 1024

/** Solo HTTPS e senza seguire i reindirizzamenti: le credenziali non finiscono altrove. */
fun http(method: String, url: String, headers: Map<String, String> = emptyMap(), body: ByteArray? = null): Reply {
    if (!url.startsWith("https://")) throw SyncError("remote", "Serve un indirizzo https://")
    try {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = false
            c.useCaches = false
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val status = c.responseCode
            val out = ByteArrayOutputStream()
            (if (status >= 400) c.errorStream else c.inputStream)?.use { input ->
                val chunk = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(chunk)
                    if (n < 0) break
                    out.write(chunk, 0, n)
                    if (out.size() > MAX_REPLY) throw SyncError("remote", "Risposta troppo grande.")
                }
            }
            val cookies = c.headerFields.entries.filter { it.key?.equals("Set-Cookie", true) == true }
                .flatMap { it.value }.associate { it.substringBefore(';').substringBefore('=') to it.substringBefore(';').substringAfter('=') }
            return Reply(status, out.toByteArray(), cookies)
        } finally {
            c.disconnect()
        }
    } catch (e: IOException) {
        throw SyncError("offline", "Server non raggiungibile.")
    }
}

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

/** Il server personale di Quattrino (server/api.ts della web app). */
class ServerRemote(private val base: String, private val headers: () -> Map<String, String>) : Remote {
    fun call(method: String, path: String, body: ByteArray? = null): Reply {
        val extra = if (body != null) mapOf("Content-Type" to "application/octet-stream") else emptyMap()
        val r = http(method, "$base/api/$path", headers() + extra, body)
        if (r.ok) return r
        throw when (r.status) {
            401 -> SyncError("auth", "Accesso scaduto o non valido.")
            404 -> SyncError("missing", "Non trovato.")
            413 -> SyncError("quota", "Spazio sul server esaurito.")
            503 -> SyncError("remote", "Server non configurato.")
            else -> SyncError("remote", "Errore del server (${r.status}).")
        }
    }

    override fun list(): List<RemoteFile> {
        val files = call("GET", "files").json().optJSONArray("files") ?: return emptyList()
        return (0 until files.length()).map { files.getJSONObject(it).let { f -> RemoteFile(f.getString("name"), f.get("version").toString()) } }
    }

    override fun read(name: String) = call("GET", "files/${enc(name)}").body
    override fun write(name: String, data: ByteArray) { call("PUT", "files/${enc(name)}", data) }
    override fun remove(name: String) { call("DELETE", "files/${enc(name)}") }

    /** Copie giornaliere: coppie (giorno, nome del file). */
    fun copies(): List<Pair<String, String>> {
        val list = call("GET", "history").json().optJSONArray("copies") ?: return emptyList()
        return (0 until list.length()).map { list.getJSONObject(it).let { c -> c.getString("day") to c.getString("name") } }
    }

    fun readCopy(day: String, name: String) = call("GET", "history/${enc(day)}/${enc(name)}").body
}

/** La cartella nascosta dell'app su Google Drive (`appDataFolder`), la stessa usata dalla web app. */
class DriveRemote(private val token: () -> String) : Remote {
    private val ids = HashMap<String, String>()
    private val api = "https://www.googleapis.com"

    private fun call(method: String, url: String, headers: Map<String, String> = emptyMap(), body: ByteArray? = null): Reply {
        val r = http(method, url, headers + ("Authorization" to "Bearer ${token()}"), body)
        if (r.ok) return r
        val text = String(r.body, Charsets.UTF_8)
        throw when {
            r.status == 401 -> SyncError("auth", "Accesso a Google scaduto.")
            "storageQuotaExceeded" in text -> SyncError("quota", "Spazio insufficiente su Google Drive.")
            else -> SyncError("remote", "Errore di Google Drive (${r.status}).")
        }
    }

    override fun list(): List<RemoteFile> {
        val found = HashMap<String, JSONObject>()
        var page = ""
        do {
            val r = call("GET", "$api/drive/v3/files?spaces=appDataFolder&pageSize=100&fields=${enc("nextPageToken,files(id,name,modifiedTime,md5Checksum)")}$page").json()
            val files = r.optJSONArray("files")
            for (i in 0 until (files?.length() ?: 0)) {
                val f = files!!.getJSONObject(i)
                val prev = found[f.getString("name")]
                if (prev == null || f.optString("modifiedTime") > prev.optString("modifiedTime")) found[f.getString("name")] = f
            }
            val next = r.optString("nextPageToken")
            page = if (next.isEmpty()) "" else "&pageToken=${enc(next)}"
        } while (page.isNotEmpty())
        ids.clear()
        found.forEach { (name, f) -> ids[name] = f.getString("id") }
        return found.values.map { RemoteFile(it.getString("name"), it.optString("md5Checksum").ifEmpty { it.optString("modifiedTime") }) }
    }

    private fun id(name: String): String? {
        if (name !in ids) list()
        return ids[name]
    }

    override fun read(name: String) = call("GET", "$api/drive/v3/files/${enc(id(name) ?: throw SyncError("remote", "File non trovato."))}?alt=media").body

    override fun write(name: String, data: ByteArray) {
        val id = id(name)
        if (id != null) {
            // HttpURLConnection non conosce PATCH: Google accetta l'intestazione sostitutiva.
            call("POST", "$api/upload/drive/v3/files/${enc(id)}?uploadType=media", mapOf("Content-Type" to "application/octet-stream", "X-HTTP-Method-Override" to "PATCH"), data)
            return
        }
        val boundary = "quattrino-${UUID.randomUUID()}"
        val meta = JSONObject().put("name", name).put("parents", org.json.JSONArray().put("appDataFolder"))
        val body = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray() +
            data + "\r\n--$boundary--".toByteArray()
        call("POST", "$api/upload/drive/v3/files?uploadType=multipart&fields=id", mapOf("Content-Type" to "multipart/related; boundary=$boundary"), body)
        ids.clear()
    }

    override fun remove(name: String) {
        val id = id(name) ?: return
        call("DELETE", "$api/drive/v3/files/${enc(id)}")
        ids.remove(name)
    }
}

enum class LoginResult { DONE, CODE, WRONG, BLOCKED, ERROR }

class LoginAnswer(val result: LoginResult, val cookies: Map<String, String>)

/** L'accesso al sito con email e password (server/auth.ts della web app). */
object Site {
    const val SESSION = "__Host-qtr_session"
    const val DEVICE = "__Host-qtr_device"
    const val PENDING = "__Host-qtr_pending"

    fun clean(raw: String): String {
        val s = raw.trim().trimEnd('/')
        return if (s.startsWith("https://")) s else "https://" + s.substringAfter("://")
    }

    fun hasLogin(base: String): Boolean {
        val r = http("GET", "$base/__auth/status")
        return r.ok && runCatching { r.json().optBoolean("enabled") }.getOrDefault(false)
    }

    private fun post(base: String, path: String, cookie: String, vararg fields: Pair<String, String>) = http(
        "POST", base + path,
        mapOf("Content-Type" to "application/x-www-form-urlencoded", "Origin" to base) + if (cookie.isEmpty()) emptyMap() else mapOf("Cookie" to cookie),
        fields.joinToString("&") { "${it.first}=${enc(it.second)}" }.toByteArray(),
    )

    private fun answer(r: Reply) = LoginAnswer(
        when {
            r.status == 303 && r.cookies[SESSION] != null -> LoginResult.DONE
            r.cookies[PENDING]?.isNotEmpty() == true -> LoginResult.CODE
            r.status == 401 -> LoginResult.WRONG
            r.status == 429 -> LoginResult.BLOCKED
            else -> LoginResult.ERROR
        },
        r.cookies,
    )

    fun login(base: String, email: String, password: String, device: String) =
        answer(post(base, "/__auth/login", if (device.isEmpty()) "" else "$DEVICE=$device", "email" to email, "password" to password))

    fun confirm(base: String, pending: String, code: String) = answer(post(base, "/__auth/code", "$PENDING=$pending", "code" to code.trim()))

    fun logout(base: String, session: String) {
        post(base, "/__auth/logout", "$SESSION=$session")
    }
}
