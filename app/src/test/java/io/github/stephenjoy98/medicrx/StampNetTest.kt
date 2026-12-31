package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.scan.Shades
import io.github.stephenjoy98.medicrx.scan.StampNet
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.Base64

class StampNetTest {
    /** The lines and answers come with the model, from the Python that trained it: the app has to read them the same. */
    @Test fun sameAsPython() {
        val net = StampNet(File("src/main/assets/stamps.bin").readBytes())
        val lines = JSONObject(File("src/test/resources/stamps-check.json").readText()).getJSONArray("lines")
        assert(lines.length() > 0)
        for (i in 0 until lines.length()) {
            val l = lines.getJSONObject(i); val b = Base64.getDecoder().decode(l.getString("line")); val w = l.getInt("width")
            val read = net.read(Shades(w, b.size / w, FloatArray(b.size) { b[it] / 63f }))
            assertEquals(l.getString("text"), read.text)
            assertEquals(l.getDouble("sure"), read.sure.toDouble(), 0.001)
        }
    }
}
