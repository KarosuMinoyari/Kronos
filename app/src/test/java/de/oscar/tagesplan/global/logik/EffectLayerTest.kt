/* Unit-Tests zu EffectLayer. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.EffectLook.EFFECT_LAYERS
import de.oscar.tagesplan.global.logik.EffectLook.EFFECT_LAYER_FADE
import de.oscar.tagesplan.global.logik.EffectLook.EFFECT_MAX_REACH
import de.oscar.tagesplan.global.logik.EffectLook.EFFECT_SOFT_ALPHA
import de.oscar.tagesplan.global.logik.EffectLook.effectAlpha
import de.oscar.tagesplan.global.logik.EffectLook.effectDepth
import de.oscar.tagesplan.global.logik.EffectLook.effectLayers
import de.oscar.tagesplan.global.logik.EffectLook.effectStrength
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Inflater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu EffectLayer; die Testnamen beschreiben den jeweiligen Fall. */
class EffectLayerTest {
    private val layered = listOf(LockEffect.Waves, LockEffect.Flames, LockEffect.Frost)

    @Test fun layerCountFollowsLevel() {
        layered.forEach { e -> (1..3).forEach { l -> assertEquals(l, effectLayers(e, l).size) } }
        // Blitze bleiben bei den Pulsen, Glitch unverändert: eine Schicht.
        listOf(LockEffect.Lightning, LockEffect.Glitch).forEach { e -> (1..3).forEach { l -> assertEquals(1, effectLayers(e, l).size) } }
        assertEquals(EFFECT_LAYERS[0], effectLayers(LockEffect.Waves, 1).single()) // Stufe 1 = bisheriger Rahmen
    }

    @Test fun layersStayInsideTheCappedDepthAndFadeInward() {
        EFFECT_LAYERS.forEach { assertTrue(it.inset + it.size <= 1f) }
        EFFECT_LAYERS.zipWithNext { a, b ->
            assertTrue(b.inset > a.inset) // gestaffelt nach innen
            assertTrue(b.inset - a.inset >= EFFECT_LAYER_FADE) // weiches Einblenden liegt vor der nächsten Schicht
            assertTrue(b.size < a.size && b.alpha < a.alpha) // kleiner und durchsichtiger
        }
        assertEquals(EFFECT_LAYERS.size, EFFECT_LAYERS.map { it.speed to it.phase }.toSet().size) // eigenes Tempo, eigene Phase
        val (w, h) = 360f to 740f
        layered.forEach { e ->
            val depth = effectDepth(e, 3, w, h)
            assertTrue(depth <= w * EFFECT_MAX_REACH + 1e-3f)
            effectLayers(e, 3).forEach { assertTrue((it.inset + it.size) * depth <= depth) }
        }
    }

    @Test fun flamesAndWavesSlightlyMoreTransparent() {
        (1..3).forEach { l ->
            listOf(LockEffect.Flames, LockEffect.Waves).forEach { e ->
                assertTrue(effectAlpha(e, l) < effectStrength(l).alpha * EFFECT_SOFT_ALPHA)
                assertTrue(effectAlpha(e, l) >= effectStrength(l).alpha * EFFECT_SOFT_ALPHA * 0.7f) // nur etwas
            }
            assertEquals(effectStrength(l).alpha * EFFECT_SOFT_ALPHA, effectAlpha(LockEffect.Glitch, l), 1e-5f) // unverändert
        }
    }
}

/** Texturen haben echten Alpha-Kanal: Schwarz ist durchsichtig und verdeckt bei additivem Zeichnen nichts. */
class EffectTextureAlphaTest {
    private val dir = File("src/main/res/drawable-nodpi")

    /** RGBA-Bild (ARGB je Pixel). */
    private class Img(val width: Int, val height: Int, val px: IntArray) { fun getRGB(x: Int, y: Int) = px[y * width + x] }

    /** Kleiner PNG-Leser (8 Bit RGBA, ohne Interlace); ImageIO fehlt im Android-Unit-Test. Prüft dabei, dass Alpha da ist. */
    private fun alpha(name: String): Img {
        val b = File(dir, "$name.png").readBytes()
        fun int(i: Int) = (b[i].toInt() and 255 shl 24) or (b[i + 1].toInt() and 255 shl 16) or (b[i + 2].toInt() and 255 shl 8) or (b[i + 3].toInt() and 255)
        val w = int(16)
        val h = int(20)
        assertEquals(8, b[24].toInt()) // Bittiefe
        assertEquals(6, b[25].toInt()) // Farbtyp RGBA = echter Alpha-Kanal
        assertEquals(0, b[28].toInt()) // kein Interlace
        val idat = ByteArrayOutputStream()
        var i = 8
        while (i < b.size) {
            val len = int(i)
            if (String(b, i + 4, 4) == "IDAT") idat.write(b, i + 8, len)
            i += len + 12
        }
        val raw = ByteArray(h * (w * 4 + 1))
        Inflater().apply { setInput(idat.toByteArray()); var n = 0; while (n < raw.size) n += inflate(raw, n, raw.size - n); end() }
        val stride = w * 4
        val cur = ByteArray(stride)
        val prev = ByteArray(stride)
        val px = IntArray(w * h)
        for (y in 0 until h) {
            val f = raw[y * (stride + 1)].toInt()
            for (x in 0 until stride) {
                val v = raw[y * (stride + 1) + 1 + x].toInt() and 255
                val a = if (x >= 4) cur[x - 4].toInt() and 255 else 0
                val up = prev[x].toInt() and 255
                val c = if (x >= 4) prev[x - 4].toInt() and 255 else 0
                cur[x] = (v + when (f) {
                    1 -> a
                    2 -> up
                    3 -> (a + up) / 2
                    4 -> { val p = a + up - c; val pa = Math.abs(p - a); val pb = Math.abs(p - up); val pc = Math.abs(p - c); if (pa <= pb && pa <= pc) a else if (pb <= pc) up else c }
                    else -> 0
                }).toByte()
            }
            for (x in 0 until w) {
                fun ch(k: Int) = cur[x * 4 + k].toInt() and 255
                px[y * w + x] = (ch(3) shl 24) or (ch(0) shl 16) or (ch(1) shl 8) or ch(2)
            }
            cur.copyInto(prev)
        }
        return Img(w, h, px)
    }

    /** Größter Alpha-Wert auf den Rändern jedes Bilds ([fw] × [fh]); [sides] false = nur oben/unten (nahtlose Bahn). */
    private fun edgeAlpha(name: String, fw: Int, fh: Int, sides: Boolean): Int {
        val img = alpha(name)
        var max = 0
        fun a(x: Int, y: Int) = img.getRGB(x, y) ushr 24
        for (fy in 0 until img.height / fh) for (fx in 0 until img.width / fw) {
            for (x in 0 until fw) { max = maxOf(max, a(fx * fw + x, fy * fh), a(fx * fw + x, fy * fh + fh - 1)) }
            if (sides) for (y in 0 until fh) { max = maxOf(max, a(fx * fw, fy * fh + y), a(fx * fw + fw - 1, fy * fh + y)) }
        }
        return max
    }

    @Test fun frameEdgesAreTransparent() {
        assertEquals(0, edgeAlpha("fx_bolt_strip", 512, 128, sides = false))
        assertEquals(0, edgeAlpha("fx_fire_particles", 192, 192, sides = true))
        assertEquals(0, edgeAlpha("fx_dot", 64, 64, sides = true))
    }

    @Test fun noOpaqueBlackPixels() {
        listOf("fx_bolt_strip", "fx_fire_particles", "fx_dot").forEach { name ->
            val img = alpha(name)
            for (y in 0 until img.height) for (x in 0 until img.width) {
                val p = img.getRGB(x, y)
                val bright = maxOf(p shr 16 and 255, p shr 8 and 255, p and 255)
                assertTrue("$name $x,$y", (p ushr 24) <= 8 || bright >= 200) // dunkel = durchsichtig
            }
        }
    }

    @Test fun iceTexturesCarryAlpha() {
        listOf("fx_ice", "fx_ice_fine", "fx_ice_glint").forEach { name ->
            val b = File(dir, "$name.webp").readBytes()
            assertEquals("VP8X", String(b, 12, 4))
            assertTrue(b[20].toInt() and 0x10 != 0) // Alpha-Flag
            assertTrue(String(b, Charsets.ISO_8859_1).contains("ALPH"))
        }
    }
}
