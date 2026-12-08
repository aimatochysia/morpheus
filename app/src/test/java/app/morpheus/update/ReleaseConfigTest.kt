package app.morpheus.update

import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseConfigTest {
    @Test fun runtimePacksComeFromMorpheusReleases() = assertEquals(
        "https://github.com/aimatochysia/morpheus/releases/download/runtime-1/dxwrapper--dxvk-2.7.1.tzst",
        ReleaseConfig.runtimeDownload("dxwrapper/dxvk-2.7.1.tzst"),
    )
}
