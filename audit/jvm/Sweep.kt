// Exhaustive sweep of the pure-Kotlin domain layer, run against the app's real sources.
import dev.tortugas.artemis.desktop.domain.*
import kotlin.math.abs

val bugs = linkedMapOf<String, MutableList<String>>()
fun bug(k: String, d: String) { bugs.getOrPut(k) { mutableListOf() }.add(d) }

fun main() {
    var n = 0L
    val panels = listOf(1366 to 768, 1920 to 1080, 1920 to 1200, 2880 to 1800, 2560 to 1600, 3840 to 2160, 5120 to 1440, 7680 to 4320, 1080 to 1920, 1600 to 2560)
    val wins = ArrayList<Pair<Int, Int>?>(); wins.add(null)
    for (w in 200..4000 step 173) for (h in 150..2400 step 119) wins.add(w to h)
    for ((pw, ph) in panels) for (win in wins) for (p in DisplayPreset.entries) for (a in AspectRatioMode.entries)
        for (s in DesktopScalingStrategy.entries) for (f in -1..4) for (m in InputMode.entries) {
            n++
            val r = DisplayResolutionCalculator.compute(p, a, s, f, m, pw, ph, win?.first, win?.second)
            val c by lazy(LazyThreadSafetyMode.NONE) { "$p $a $s x$f $m panel=${pw}x$ph win=$win -> ${r.label} ${r.scaleBadge}" }
            if (r.width % 2 != 0 || r.height % 2 != 0) bug("odd dimension", c)
            if (r.width !in 640..7680 || r.height !in 360..4320) bug("out of bounds", c)
            if (m == InputMode.GAMING_CAPTURED && r.appliedIntegerScale != 1) bug("gaming scaled", c)
            a.ratio?.let { q ->
                val e = abs(r.width.toDouble() / r.height - q) / q
                if (e > 0.02) bug("locked aspect ratio $a off by >2%", c + " got=%.3f want=%.3f".format(r.width.toDouble() / r.height, q))
            }
            if (p == DisplayPreset.MATCH_WINDOW_SIZE && win != null && win.first >= 640 && win.second >= 360 && r.appliedIntegerScale == 1 && (r.width > win.first || r.height > win.second)) bug("stream larger than window", c)
        }
    println("resolution combinations: $n")

    // DPI command matching
    fun cmds(vararg x: String) = x.mapIndexed { i, s -> ServerCommandEntry("$i", s) }
    for (d in listOf(100, 125, 150, 175, 200, 225)) for (t in listOf("DPI $d%", "DPI $d", "Set DPI $d%", "$d% DPI", "dpi: $d", "SetDpi $d", "SetDpi $d%", "DPI$d", "Scale $d%"))
        if (DisplayResolutionCalculator.findDpiServerCommandId(cmds(t), d) == null) bug("DPI name not matched", "'$t'")
    for (d in listOf(100, 125, 150)) for (t in listOf("DPI ${d}0%", "DPI 1$d%"))
        if (DisplayResolutionCalculator.findDpiServerCommandId(cmds(t), d) != null) bug("DPI false match", "'$t' for $d")

    // launch URIs: must return Failure, never throw
    val bad = listOf("", "x", "://", "artemisdesktop://", "artemisdesktop://launch", "artemisdesktop://launch?host=%", "artemisdesktop://launch?host=%zz&app=a",
        "artemisdesktop://launch?host=a&app=%E0%A4", "artemisdesktop://launch?host=a&app=b&width=99999999999", "artemisdesktop://launch?host=a&app=b&fps=0", "ARTEMISDESKTOP://LAUNCH?host=a&app=b")
    for (u in bad) try { println("  uri '$u' -> ${DesktopLaunchContract.parseLaunchUri(u).toString().take(140)}") } catch (e: Throwable) { bug("URI parser throws", "'$u' -> $e") }
    val r = DesktopLaunchContract.parseLaunchUri("artemisdesktop://launch?host=a&app=b&width=1280")
    println("  width without height -> $r")
    println("  height 400 -> " + DesktopLaunchContract.parseLaunchUri("artemisdesktop://launch?host=a&app=b&width=640&height=400").toString().take(120))

    // desktop-app classification
    for (t in listOf("Desktop", "Virtual Desktop", "Desktop Dungeons", "Internet Explorer", "Explorer's Quest", "Remote Desktop Manager")) println("  isDesktopApp('$t') = ${AppEntry.isLikelyDesktopApp(t)}")

    // preference codec
    val ok = DesktopPreferencesCodec.encode(DesktopPreferences())
    for ((k, j) in mapOf("truncated" to ok.dropLast(20), "unknown enum" to ok.replace("AUTO_MATCH_DISPLAY", "FUTURE_PRESET"), "wrong type" to ok.replace("150", "\"x\""), "not json" to "hello", "null" to "null"))
        try { println("  prefs $k -> ${DesktopPreferencesCodec.decode(j)::class.simpleName}") } catch (e: Throwable) { bug("prefs decode throws", "$k $e") }

    // slow pointer motion: what the app keeps after scaling and Int truncation
    for (density in listOf(1f, 1.5f, 2f, 2.5f)) for (d in listOf(1f, 2f, 3f, 5f)) {
        val s = PointerScaler.scaleRelativeDelta(1f, density, 1f)
        val kept = (d * s).toInt(); val want = d * s
        println("  density $density delta $d -> sends $kept of %.2f (%.0f%% kept)".format(want, 100 * kept / want))
    }
    println("\nVIOLATIONS"); bugs.forEach { (k, v) -> println("$k: ${v.size}"); v.shuffled(java.util.Random(1)).take(4).forEach { println("    $it") } }
}
