package app.absentmotion.pc

import app.absentmotion.editor.midpoints
import app.absentmotion.editor.Run
import app.absentmotion.editor.repeatRun
import app.absentmotion.editor.withRunToEnd
import app.absentmotion.editor.withPatternOnMarkers
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.keyframes
import org.junit.Assert.assertEquals
import org.junit.Test

class PatternActionsTest {
    private fun layer(keys: String) = Scene.parse(
        """<scene width="400" height="400" fps="30" totalTime="4000"><shape id="1" startTime="0" endTime="4000" s=".rect">
        <transform><scale>$keys</scale></transform></shape></scene>"""
    ).layers.single()

    @Test fun putsThePatternOnEveryMarkerEvenWhenTheKeysCoverTheClip() {
        val start = layer("""<kf t="0.0" v="1,1"/><kf t="1.0" v="0.8,0.8" e="bounce 1 1"/>""")
        val keys = start.withPatternOnMarkers(PropRef.Scale, listOf(1000, 2000, 3000))!!.element(PropRef.Scale)!!.keyframes
        assertEquals(listOf("1,1", "0.8,0.8", "1,1", "0.8,0.8"), keys.map { it.v })
        assertEquals(listOf(0.25f, 0.5f, 0.75f), keys.drop(1).map { it.t })
        assertEquals("bounce 1 1", keys[2].e)
    }

    @Test fun findsARotationRepeatHiddenByLaterKeysAndByHandDraggedValues() {
        assertEquals(Run(0, 2, 2), repeatRun(listOf("-20", "20", "-20", "0", "0", "0", "0")))
        assertEquals(Run(0, 3, 2), repeatRun(listOf("-20", "20", "-19.2", "20.8")))
        assertEquals(Run(1, 4, 2), repeatRun(listOf("0", "30", "-30", "30", "-30")))
        assertEquals(null, repeatRun(listOf("0", "10", "20", "30")))
    }

    @Test fun carriesARepeatToTheEndOfTheLayer() {
        val start = layer("""<kf t="0.0" v="1,1"/><kf t="0.2" v="2,2"/><kf t="0.4" v="1,1"/><kf t="0.45" v="5,5"/>""")
        val keys = start.withRunToEnd(PropRef.Scale, Run(0, 2, 2))!!.element(PropRef.Scale)!!.keyframes
        assertEquals(listOf("1,1", "2,2", "1,1", "2,2", "1,1", "2,2"), keys.map { it.v })
    }

    @Test fun findsMarkersInBetween() {
        assertEquals(listOf(150, 350), midpoints(listOf(100, 200, 500)))
    }
}
