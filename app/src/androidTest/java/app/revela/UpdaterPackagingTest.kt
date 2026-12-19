package app.revela

import android.Manifest
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What the flavour actually shipped, read from the installed package rather than from the source.
 * The github build carries the self-updater and the two permissions it needs; the F-Droid build
 * carries neither, which is the whole point of splitting them.
 */
@RunWith(AndroidJUnit4::class)
class UpdaterPackagingTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun requestedPermissions(): List<String> = context.packageManager
        .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        .requestedPermissions
        ?.toList()
        .orEmpty()

    private val updaterEnabled: Boolean
        get() = (context.applicationContext as RevelaApp).updater.enabled

    @Test
    fun networkPermissionIsDeclaredOnlyWhenTheUpdaterIs() {
        val permissions = requestedPermissions()
        assertEquals(
            "INTERNET must be declared by exactly the builds that ship the updater",
            updaterEnabled,
            Manifest.permission.INTERNET in permissions,
        )
        assertEquals(
            "REQUEST_INSTALL_PACKAGES must be declared by exactly the builds that ship the updater",
            updaterEnabled,
            Manifest.permission.REQUEST_INSTALL_PACKAGES in permissions,
        )
    }

    @Test
    fun theAppAsksForNoPermissionOfItsOwnBeyondTheUpdater() {
        // Editing a photo handed to the app and writing the result through MediaStore needs no
        // permission at all. Anything else here would be a regression worth noticing.
        val unexpected = requestedPermissions()
            .filter { it.startsWith("android.permission.") }
            .filterNot {
                it == Manifest.permission.INTERNET ||
                    it == Manifest.permission.REQUEST_INSTALL_PACKAGES
            }
        assertEquals("unexpected permissions: $unexpected", emptyList<String>(), unexpected)
    }

    @Test
    fun theUpdateFileProviderExistsOnlyWhenTheUpdaterDoes() {
        val authority = "${context.packageName}.updates"
        val provider = context.packageManager.resolveContentProvider(authority, 0)
        if (updaterEnabled) {
            assertEquals(
                "the provider authority must follow the application ID",
                context.packageName,
                provider?.packageName,
            )
        } else {
            assertFalse("the F-Droid build must not ship the update provider", provider != null)
        }
    }
}
