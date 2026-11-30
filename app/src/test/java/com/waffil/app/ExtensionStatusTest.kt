package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.extensions.ExtensionInfo
import com.waffil.app.data.extensions.ExtensionStatus
import com.waffil.app.data.extensions.InstalledExtension
import com.waffil.app.data.extensions.statusOf
import org.junit.Test

class ExtensionStatusTest {
    private val info = ExtensionInfo("Zeta", "pkg.zeta", "zeta.apk", "en", "1.4.5", 5, false, emptyList())

    private fun installed(code: Long) = InstalledExtension("pkg.zeta", "Zeta", "1.4.$code", code)

    @Test
    fun notInstalledWhenMissing() {
        assertThat(statusOf(info, null)).isEqualTo(ExtensionStatus.NOT_INSTALLED)
    }

    @Test
    fun updateWhenRepositoryIsNewer() {
        assertThat(statusOf(info, installed(4))).isEqualTo(ExtensionStatus.UPDATE)
    }

    @Test
    fun installedWhenSameOrNewer() {
        assertThat(statusOf(info, installed(5))).isEqualTo(ExtensionStatus.INSTALLED)
        assertThat(statusOf(info, installed(6))).isEqualTo(ExtensionStatus.INSTALLED)
    }
}
