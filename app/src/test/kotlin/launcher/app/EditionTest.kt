package launcher.app

import android.Manifest
import kotlinx.coroutines.runBlocking
import launcher.contracts.Access
import launcher.contracts.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditionTest {
    private val app = RuntimeEnvironment.getApplication()

    @Test fun `the whole edition offers everything`() = assertEquals(Access.entries.toSet(), AndroidPhone(app).offered)

    @Test fun `an edition built without reading texts says so and offers the rest`() {
        val built = shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName)
        built.requestedPermissions = built.requestedPermissions!!.filter { it != Manifest.permission.READ_SMS }.toTypedArray()
        val phone = AndroidPhone(app)
        assertEquals(Access.entries - Access.READ_TEXTS, phone.offered.toList())
        assertThrows(Problem::class.java) { runBlocking { phone.allow(Access.READ_TEXTS) } }
    }
}
