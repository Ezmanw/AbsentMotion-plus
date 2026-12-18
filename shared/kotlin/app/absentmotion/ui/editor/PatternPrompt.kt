package app.absentmotion.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import app.absentmotion.R
import app.absentmotion.editor.CycleMode
import app.absentmotion.editor.EditorState
import app.absentmotion.editor.keyframedRefs
import app.absentmotion.editor.repeatRun
import app.absentmotion.editor.withGraphEverywhere
import app.absentmotion.editor.withPatternOnMarkers
import app.absentmotion.editor.withRunToEnd
import app.absentmotion.editor.withRuntimeLoop
import app.absentmotion.model.Layer
import app.absentmotion.model.PropRef
import app.absentmotion.model.keyframes
import androidx.compose.ui.res.stringResource
import app.absentmotion.ui.theme.Am

private data class Offer(val layer: Long, val ref: PropRef, val graph: String?)

private data class Keys(val values: List<String>, val graphs: List<String>)

private fun Layer.keys(ref: PropRef): Keys {
    val keys = element(ref)?.keyframes.orEmpty()
    return Keys(keys.map { it.v }, keys.map { it.e?.takeIf { e -> e.isNotBlank() } ?: "linear" })
}

private fun Layer.stillWanted(offer: Offer): Boolean {
    val element = element(offer.ref) ?: return false
    val keys = keys(offer.ref)
    return if (offer.graph == null) element["loop"] == null && repeatRun(keys.values) != null
    else keys.graphs.size > 2 && keys.graphs.drop(1).any { it != offer.graph }
}

@Composable
internal fun PatternPrompt(state: EditorState) {
    val seen = remember { HashMap<Long, Map<PropRef, Keys>>() }
    val refused = remember { HashSet<Offer>() }
    var graphOffer by remember { mutableStateOf<Offer?>(null) }
    var loopOffer by remember { mutableStateOf<Offer?>(null) }
    val selected = state.selectedLayer
    LaunchedEffect(selected?.id, selected?.node) {
        val layer = selected ?: return@LaunchedEffect
        val now = layer.keyframedRefs().associateWith { layer.keys(it) }
        val before = seen.put(layer.id, now) ?: return@LaunchedEffect
        for ((ref, keys) in now) {
            val old = before[ref] ?: Keys(emptyList(), emptyList())
            if (old == keys) continue
            val resized = old.graphs.size != keys.graphs.size
            val edited = if (resized) null else keys.graphs.indices.lastOrNull { it > 0 && keys.graphs[it] != old.graphs[it] }
            val graph = edited?.let { keys.graphs[it] } ?: keys.graphs.drop(1).lastOrNull { it != "linear" }.takeIf { resized }
            if (graph != null) Offer(layer.id, ref, graph).takeIf { it !in refused }?.let { graphOffer = it }
            val changed = keys.values.indices.lastOrNull { old.values.getOrNull(it) != keys.values[it] }
            if (changed != null && repeatRun(keys.values, changed) != null) Offer(layer.id, ref, null).takeIf { it !in refused }?.let { loopOffer = it }
        }
    }
    val offer = listOfNotNull(graphOffer, loopOffer).firstOrNull { state.scene.layer(it.layer)?.stillWanted(it) == true } ?: return
    val layer = state.scene.layer(offer.layer) ?: return
    val ref = offer.ref
    val markers = state.scene.bookmarks
    fun close() {
        if (offer.graph == null) loopOffer = null else graphOffer = null
    }
    fun apply(change: (Layer) -> Layer?) {
        close()
        state.edit { scene -> scene.update(offer.layer) { change(it) ?: it } }
        state.scene.layer(offer.layer)?.let { changed -> seen[offer.layer] = changed.keyframedRefs().associateWith { changed.keys(it) } }
    }
    Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, 72)) {
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).background(Am.Panel).padding(horizontal = 12.dp, vertical = 8.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Text(
                stringResource(if (offer.graph == null) R.string.pattern_loop_question else R.string.pattern_graph_question),
                color = Am.OnDark, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            )
            if (offer.graph == null) {
                val keys = layer.keys(ref)
                val run = repeatRun(keys.values)
                val whole = run != null && run.start == 0 && run.end == keys.values.lastIndex
                PromptButton(stringResource(R.string.loop), true) {
                    apply { if (whole || run == null) it.withRuntimeLoop(ref, CycleMode.Repeat, 0) else it.withRunToEnd(ref, run) }
                }
                if (layer.withPatternOnMarkers(ref, markers) != null) {
                    PromptButton(stringResource(R.string.pattern_on_markers), true) { apply { it.withPatternOnMarkers(ref, markers) } }
                }
            } else {
                PromptButton(stringResource(R.string.pattern_graph_apply), true) { apply { it.withGraphEverywhere(ref, offer.graph) } }
            }
            PromptButton(stringResource(R.string.cancel), false) { refused.add(offer); close() }
        }
    }
}

@Composable
private fun PromptButton(label: String, primary: Boolean, onClick: () -> Unit) {
    Text(
        label,
        Modifier.clip(RoundedCornerShape(8.dp)).background(if (primary) Am.Accent else Am.Button).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        color = if (primary) Am.OnAccent else Am.OnDark, fontSize = 13.sp, maxLines = 1,
    )
}
