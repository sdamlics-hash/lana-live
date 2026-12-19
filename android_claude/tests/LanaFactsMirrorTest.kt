package ai.dreibus.lanalive

import org.junit.Assert.*
import org.junit.Test

class LanaFactsMirrorTest {
    @Test fun doesNothingUntilInstalled() {
        assertFalse(LanaFactsMirror.add("мой любимый цвет синий"))
    }
}
