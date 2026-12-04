package de.cuzimlion.f1.live

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import de.cuzimlion.f1.MainActivity
import de.cuzimlion.f1.R
import de.cuzimlion.f1.data.Espn
import de.cuzimlion.f1.data.FootballStore
import de.cuzimlion.f1.data.Match
import de.cuzimlion.f1.widget.BayernWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Verfolgt ein Bayern-Spiel: Spielstand in der Leiste und im Widget, Meldung bei Toren und zum Abpfiff. */
class MatchService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { finish(); return START_NOT_STICKY }
        Channels.create(this)
        val data = FootballStore.get(this).data.value
        val ok = runCatching {
            ServiceCompat.startForeground(
                this, NOTIF_ID, ongoing(data.liveFor() ?: data.nextFor()),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
            )
        }.isSuccess
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        if (job == null) {
            _running.value = true
            job = scope.launch { follow() }
        }
        return START_STICKY
    }

    private suspend fun follow() {
        val store = FootballStore.get(this)
        val started = System.currentTimeMillis()
        var lastGoals = -1
        var matchId: String? = null
        var followed = false
        while (true) {
            store.refresh(force = true, quick = true)
            val now = System.currentTimeMillis()
            val d = store.data.value
            val m = pick(d.team(), now) ?: break
            if (m.id != matchId) { matchId = m.id; lastGoals = -1; followed = false }
            if (!m.isOver) followed = true
            val goals = (m.homeScore ?: 0) + (m.awayScore ?: 0)
            if (m.hasScore && lastGoals >= 0 && goals > lastGoals) goalAlert(m)
            if (m.hasScore) lastGoals = goals else if (m.state == "pre") lastGoals = 0
            if (Channels.canNotify(this)) runCatching { NotificationManagerCompat.from(this).notify(NOTIF_ID, ongoing(m)) }
            runCatching { BayernWidget.updateNow(this) }
            if (m.isOver) { if (followed) finalAlert(m); break }
            if (now - started > 4 * 3_600_000L) break
            delay(if (m.isLive) 40_000L else 60_000L)
        }
        finish()
    }

    private fun open(m: Match?, req: Int) = PendingIntent.getActivity(
        this, req,
        Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, m?.let { "match:${it.id}" } ?: "football")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun ongoing(m: Match?): Notification {
        val stop = PendingIntent.getService(
            this, 12, Intent(this, MatchService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = m?.let { "${it.home.short} ${it.score} ${it.away.short}" } ?: "FC Bayern live"
        val text = when {
            m == null -> "Verbinde …"
            m.isLive -> "${m.liveLabel} · ${m.comp.label}"
            m.isOver -> "Abpfiff · ${m.comp.label}"
            else -> "Anpfiff ${de.cuzimlion.f1.ui.Fmt.time(m.time)} · ${m.comp.label}"
        }
        val goals = m?.events?.joinToString("\n") { e ->
            val team = if (e.teamId == m.home.id) m.home.abbr else m.away.abbr
            "${e.minute}  $team  ${e.player}${if (e.kind == "red") " (Rot)" else if (e.kind == "own") " (ET)" else ""}"
        }.orEmpty()
        return NotificationCompat.Builder(this, Channels.MATCH)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (goals.isBlank()) text else "$text\n$goals"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open(m, 10))
            .addAction(0, "Beenden", stop)
            .setColor(0xFFDC052D.toInt())
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
    }

    private fun goalAlert(m: Match) {
        if (!Channels.canNotify(this)) return
        val last = m.events.lastOrNull { it.kind != "red" }
        val forBayern = last?.let { (it.teamId == Espn.BAYERN) != (it.kind == "own") }
        val head = when (forBayern) { true -> "TOOOR für Bayern!"; false -> "Gegentor"; null -> "Tor!" }
        val n = NotificationCompat.Builder(this, Channels.GOALS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$head ${m.home.short} ${m.score} ${m.away.short}")
            .setContentText(listOfNotNull(last?.minute, last?.player?.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { m.liveLabel })
            .setContentIntent(open(m, 11))
            .setAutoCancel(true)
            .setColor(0xFFDC052D.toInt())
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(GOAL_ID_BASE + ((m.homeScore ?: 0) + (m.awayScore ?: 0)), n) }
    }

    private fun finalAlert(m: Match) {
        if (!Channels.canNotify(this) || !m.hasScore) return
        val res = when (m.resultFor(Espn.BAYERN)) { 'S' -> "Sieg"; 'N' -> "Niederlage"; 'U' -> "Unentschieden"; else -> "Abpfiff" }
        val n = NotificationCompat.Builder(this, Channels.GOALS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$res: ${m.home.short} ${m.score} ${m.away.short}")
            .setContentText(m.comp.label)
            .setContentIntent(open(m, 13))
            .setAutoCancel(true)
            .setColor(0xFFDC052D.toInt())
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(FINAL_ID, n) }
    }

    private fun finish() {
        job?.cancel(); job = null
        _running.value = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        scope.launch { runCatching { BayernWidget.updateNow(this@MatchService) } }
    }

    override fun onDestroy() {
        _running.value = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val NOTIF_ID = 43
        const val FINAL_ID = 44
        const val GOAL_ID_BASE = 500
        const val ACTION_STOP = "de.cuzimlion.f1.STOP_MATCH"
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        /** Welches Spiel gerade verfolgt wird: läuft, beginnt in < 30 Min. oder ist vor < 15 Min. zu Ende gegangen. */
        fun pick(games: List<Match>, now: Long): Match? =
            games.firstOrNull { it.isLive }
                ?: games.firstOrNull { !it.isOver && it.time - now in -3 * 3_600_000L..30 * 60_000L }
                ?: games.lastOrNull { it.isOver && now - it.time in 0..(2 * 3_600_000L + 45 * 60_000L) }

        fun start(context: Context) {
            if (_running.value) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, MatchService::class.java)) }
        }
    }
}
