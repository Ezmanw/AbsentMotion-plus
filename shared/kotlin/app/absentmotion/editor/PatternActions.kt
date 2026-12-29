package app.absentmotion.editor

import app.absentmotion.model.Keyframe
import app.absentmotion.model.Layer
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.keyframes
import app.absentmotion.model.withKeyframes
import kotlin.math.abs

private const val SAME_TIME = 1e-4f

internal data class Run(val start: Int, val end: Int, val period: Int)

private fun numbers(value: String): List<Float>? {
    val parts = value.split(',').map { it.trim().toFloatOrNull() ?: return null }
    return parts.takeIf { it.isNotEmpty() }
}

private fun sameValues(values: List<String>): (Int, Int) -> Boolean {
    val parsed = values.map(::numbers)
    val width = parsed.firstOrNull()?.size ?: 0
    val slack = FloatArray(width) { i ->
        val column = parsed.mapNotNull { it?.getOrNull(i) }
        if (column.isEmpty()) 0f else maxOf(0.12f * (column.max() - column.min()), 1e-3f)
    }
    return { a, b ->
        val x = parsed[a]
        val y = parsed[b]
        if (x == null || y == null || x.size != y.size || x.size != width) values[a] == values[b]
        else x.indices.all { abs(x[it] - y[it]) <= slack[it] }
    }
}

internal fun repeatRun(values: List<String>, at: Int? = null): Run? {
    if (values.size < 3 || values.size > 2000) return null
    val same = sameValues(values)
    var best: Run? = null
    for (start in 0..values.size - 3) {
        for (period in 2..minOf(8, values.size - start - 1)) {
            var end = start + period
            while (end < values.size && same(end, end - period)) end++
            end--
            val length = end - start + 1
            if (length < maxOf(3, period + 1)) continue
            if ((start + 1..start + period - 1).all { same(it, start) }) continue
            if (at != null && at !in start..end) continue
            val found = best
            if (found == null || length > found.end - found.start + 1) best = Run(start, end, period)
        }
    }
    return best
}

internal fun Layer.markerFractions(markers: List<Int>): List<Float> {
    val length = (endTime - startTime).toFloat()
    if (length <= 0f) return emptyList()
    return markers.filter { it in startTime..endTime }.map { (it - startTime) / length }.distinct().sorted()
}

internal fun Layer.withPatternOnMarkers(ref: PropRef, markers: List<Int>): Layer? {
    val element = element(ref) ?: return null
    val keys = element.keyframes
    if (keys.size < 2) return null
    val run = repeatRun(keys.map { it.v })
    val from = run?.start ?: 0
    val period = run?.period ?: keys.size
    val times = markerFractions(markers)
    if (times.isEmpty() || times.size >= MAX_LOOP_KEYS) return null
    val lead = if (times.first() > SAME_TIME) listOf(keys.first().copy(t = minOf(keys.first().t, times.first() - SAME_TIME).coerceAtLeast(0f), gen = null)) else emptyList()
    val out = lead + times.mapIndexed { i, t ->
        val step = (i + lead.size) % period
        keys[from + step].copy(t = t, e = if (step == 0) keys.getOrNull(from + period)?.e ?: keys[from + 1].e else keys[from + step].e, gen = null)
    }
    return withElement(ref, element.withKeyframes(out))
}

internal fun Layer.withRunToEnd(ref: PropRef, run: Run): Layer? {
    val element = element(ref) ?: return null
    val keys = element.keyframes
    if (run.end > keys.lastIndex) return null
    val gaps = (1..run.period).map { keys[run.start + it].t - keys[run.start + it - 1].t }
    if (gaps.any { it <= SAME_TIME }) return null
    val out = ArrayList<Keyframe>(keys.subList(0, run.end + 1))
    var index = run.end + 1
    while (out.size < MAX_LOOP_KEYS) {
        val step = (index - run.start - 1) % run.period
        val t = out.last().t + gaps[step]
        if (t > 1f + SAME_TIME) break
        val like = keys[run.start + 1 + step]
        out.add(like.copy(t = t.coerceAtMost(1f), gen = null))
        index++
    }
    if (out.size == run.end + 1) return null
    return withElement(ref, element.withKeyframes(out))
}

internal fun Layer.withGraphEverywhere(ref: PropRef, graph: String): Layer? {
    val element = element(ref) ?: return null
    val keys = element.keyframes
    if (keys.size < 2) return null
    return withElement(ref, element.withKeyframes(keys.mapIndexed { i, k -> if (i == 0) k else k.copy(e = graph) }))
}

internal fun midpoints(markers: List<Int>): List<Int> = markers.sorted().zipWithNext().map { (a, b) -> a + (b - a) / 2 }

internal fun Scene.withMarkersInBetween(): Scene = withBookmarks(midpoints(bookmarks), beat = true)

fun EditorState.addMarkersInBetween() = edit { it.withMarkersInBetween() }

fun EditorState.keyframesOnMarkers(id: Long): Boolean {
    val layer = scene.layer(id) ?: return false
    val markers = scene.bookmarks
    val refs = layer.keyframedRefs().filter { layer.withPatternOnMarkers(it, markers) != null }
    if (refs.isEmpty()) return false
    edit { current ->
        current.update(id) { start -> refs.fold(start) { done, ref -> done.withPatternOnMarkers(ref, markers) ?: done } }
    }
    return true
}

suspend fun EditorState.markBeatsNote(context: android.content.Context): String = try {
    markBeats(context).let {
        if (it == 0) context.getString(app.absentmotion.R.string.menu_no_new_beats)
        else context.resources.getQuantityString(app.absentmotion.R.plurals.menu_beats_marked, it, it.toString())
    }
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Exception) {
    app.absentmotion.i18n.failureText(context.getString(app.absentmotion.R.string.menu_beats_not_found), e)
}
