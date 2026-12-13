package app.absentmotion.pc

import app.absentmotion.model.Scene
import app.absentmotion.pc.engine.DesktopEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OscillateOrbitTest {
    private fun dot(engine: DesktopEngine, ms: Int): Triple<Double, Double, Int> {
        val image = engine.render(ms, 400, 400)
        val hit = (0 until 400).flatMap { y -> (0 until 400).map { x -> x to y } }.filter { (x, y) -> image.getRGB(x, y).let { (it shr 16 and 255) > 200 && (it shr 8 and 255) < 60 && (it and 255) < 60 } }
        return Triple(hit.map { it.first }.average(), hit.map { it.second }.average(), hit.size)
    }

    @Test fun orbitSwingsSidewaysAndGrowsWhenItComesForward() {
        val root = File("..").canonicalFile
        fun scene(direction: Int) = Scene.parse(
            """<scene width="400" height="400" fps="30" totalTime="4000" bgcolor="#ff000000">
            <shape id="1" startTime="0" endTime="4000" fillType="color" s=".rect"><transform><location value="200,200,0"/></transform>
            <property name="size" type="vec2" value="20,20"/><fillColor value="#ffff0000"/>
            <effect id="absent.oscillate" hidden="false"><property name="direction" type="float" value="$direction"/><property name="angle" type="float" value="0"/><property name="frequency" type="float" value="1"/><property name="magnitude" type="float" value="80"/></effect>
            </shape></scene>"""
        )
        DesktopEngine(root.resolve("shared/assets"), root).use { engine ->
            engine.setScene(scene(2), null)
            val (start, front, side, back) = listOf(0, 250, 500, 750).map { dot(engine, it) }
            listOf(start, front, side, back).forEach { assertEquals(200.0, it.second, 2.0) }
            assertEquals(280.0, start.first, 2.0)
            assertEquals(120.0, side.first, 2.0)
            assertTrue(front.third > start.third * 1.1)
            assertTrue(back.third < start.third * 0.95)
            engine.setScene(scene(0), null)
            val line = listOf(0, 250, 500, 750).map { dot(engine, it) }
            line.forEach { assertEquals(200.0, it.second, 2.0) }
        }
    }

    @Test fun orbitGoesBehindTheLayerBelowOnTheWayBackButStaysAboveAFullBackdrop() {
        val root = File("..").canonicalFile
        fun shape(id: Int, size: String, colour: String, extra: String = "") =
            """<shape id="$id" startTime="0" endTime="4000" fillType="color" s=".rect"><transform><location value="200,200,0"/></transform>
            <property name="size" type="vec2" value="$size"/><fillColor value="$colour"/>$extra</shape>"""
        val orbit = """<effect id="absent.oscillate" hidden="false"><property name="direction" type="float" value="2"/><property name="angle" type="float" value="0"/><property name="frequency" type="float" value="1"/><property name="magnitude" type="float" value="10"/></effect>"""
        val backdrop = shape(1, "600,600", "#ff000000")
        val dot = shape(3, "20,20", "#ffff0000", orbit)
        DesktopEngine(root.resolve("shared/assets"), root).use { engine ->
            fun load(layers: String) = engine.setScene(Scene.parse("""<scene width="400" height="400" fps="30" totalTime="4000" bgcolor="#ff000000">$layers</scene>"""), null)
            load(backdrop + shape(2, "100,100", "#ff0000ff") + dot)
            assertTrue(dot(engine, 250).third > 300)
            assertEquals(0, dot(engine, 750).third)
            load(backdrop + dot)
            assertTrue(dot(engine, 750).third > 300)
        }
    }
}
