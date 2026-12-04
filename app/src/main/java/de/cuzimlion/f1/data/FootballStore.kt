package de.cuzimlion.f1.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/** Lädt Spiele und Tabellen und speichert sie als Dateien (offline sofort da). */
class FootballStore private constructor(private val context: Context) {
    private val dir = File(context.filesDir, "football").apply { mkdirs() }
    private val mutex = Mutex()

    private val _data = MutableStateFlow(load())
    val data: StateFlow<FootballData> = _data.asStateFlow()

    private fun file(key: String) = File(dir, "$key.json")

    private fun load(): FootballData = runCatching {
        val matches = Comp.entries.flatMap { c ->
            file("games_${c.name}").takeIf { it.exists() }?.readText()?.let { runCatching { Espn.parseScoreboard(it, c) }.getOrNull() }.orEmpty()
        }
        val tables = Comp.entries.filter { it.hasTable }.mapNotNull { c ->
            file("table_${c.name}").takeIf { it.exists() }?.readText()?.let { raw ->
                runCatching { Espn.parseStandings(raw) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { c to it }
            }
        }.toMap()
        FootballData(sort(matches), tables, file("games_BL").takeIf { it.exists() }?.lastModified() ?: 0L)
    }.getOrDefault(FootballData())

    private fun sort(list: List<Match>) = list.distinctBy { it.id }.sortedWith(compareBy({ it.time }, { it.comp.ordinal }))

    /**
     * Alles neu laden. Normal höchstens alle 5 Minuten, während ein Spiel läuft alle 30 Sekunden.
     * [quick] lädt nur die heutigen Spiele (für den Live-Ticker).
     */
    suspend fun refresh(force: Boolean = false, quick: Boolean = false): Result<FootballData> = mutex.withLock {
        val cur = _data.value
        val age = System.currentTimeMillis() - cur.fetchedAt
        val limit = if (cur.anyLive()) 30_000L else 5 * 60_000L
        if (!force && cur.matches.isNotEmpty() && age < limit) return@withLock Result.success(cur)
        if (quick && cur.matches.isNotEmpty()) return@withLock refreshToday(cur)
        runCatching {
            val now = System.currentTimeMillis()
            val raw = withContext(Dispatchers.IO) {
                coroutineScope {
                    val games = Comp.entries.associateWith { c -> async { runCatching { Net.get(Espn.scoreboardUrl(c, now)) }.getOrNull() } }
                    val tables = Comp.entries.filter { it.hasTable }.associateWith { c -> async { runCatching { Net.get(Espn.standingsUrl(c)) }.getOrNull() } }
                    games.mapValues { it.value.await() } to tables.mapValues { it.value.await() }
                }
            }
            val (games, tables) = raw
            if (games.values.all { it == null }) error("Keine Verbindung")
            val matches = Comp.entries.flatMap { c ->
                val txt = games[c]
                val parsed = txt?.let { runCatching { Espn.parseScoreboard(it, c) }.getOrNull() }
                if (parsed != null) { file("games_${c.name}").writeText(txt!!); parsed }
                else cur.matches.filter { it.comp == c } // alter Stand bleibt
            }
            val newTables = cur.tables.toMutableMap()
            tables.forEach { (c, txt) ->
                val rows = txt?.let { runCatching { Espn.parseStandings(it) }.getOrNull() }
                if (!rows.isNullOrEmpty()) { file("table_${c.name}").writeText(txt!!); newTables[c] = rows }
            }
            FootballData(sort(matches), newTables, now).also { _data.value = it }
        }
    }

    /** Nur heutige Spiele neu holen und in den Bestand einsetzen. */
    private suspend fun refreshToday(cur: FootballData): Result<FootballData> = runCatching {
        val now = System.currentTimeMillis()
        val comps = cur.matches.filter { kotlin.math.abs(it.time - now) < 36 * 3_600_000L }.map { it.comp }.distinct()
            .ifEmpty { return@runCatching cur }
        val fresh = withContext(Dispatchers.IO) {
            coroutineScope {
                comps.map { c -> async { runCatching { Espn.parseScoreboard(Net.get(Espn.todayUrl(c, now)), c) }.getOrNull() } }.map { it.await() }
            }
        }.filterNotNull().flatten()
        if (fresh.isEmpty()) error("Keine Verbindung")
        val byId = fresh.associateBy { it.id }
        val merged = cur.matches.map { byId[it.id] ?: it } + fresh.filter { f -> cur.matches.none { it.id == f.id } }
        FootballData(sort(merged), cur.tables, now).also { _data.value = it }
    }

    /** Nur für Tests: Daten direkt setzen. */
    fun setForTest(d: FootballData) { _data.value = d }

    companion object {
        @Volatile private var instance: FootballStore? = null
        fun get(context: Context): FootballStore =
            instance ?: synchronized(this) { instance ?: FootballStore(context.applicationContext).also { instance = it } }
    }
}

/** Vereinslogos: klein geladen, im Speicher und auf der Platte zwischengespeichert. */
object Logos {
    private val mem = LruCache<String, Bitmap>(80)

    fun cached(teamId: String): Bitmap? = mem.get(teamId)

    suspend fun get(context: Context, teamId: String): Bitmap? {
        if (teamId.isBlank()) return null
        mem.get(teamId)?.let { return it }
        return withContext(Dispatchers.IO) {
            val f = File(File(context.cacheDir, "logos").apply { mkdirs() }, "$teamId.png")
            val bytes = if (f.exists() && f.length() > 0 && System.currentTimeMillis() - f.lastModified() < 30L * 86_400_000L) f.readBytes()
            else runCatching {
                val req = Request.Builder().url(Espn.logoUrl(teamId)).header("User-Agent", "Mozilla/5.0 (Linux; Android 14) F1-App").build()
                Net.http.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null }
            }.getOrNull()?.also { runCatching { f.writeBytes(it) } } ?: (if (f.exists()) f.readBytes() else null)
            bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.also { mem.put(teamId, it) }
        }
    }
}
