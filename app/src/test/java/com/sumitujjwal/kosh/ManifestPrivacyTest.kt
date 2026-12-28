package com.sumitujjwal.kosh

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ManifestPrivacyTest {
    @Test
    fun appDeclaresNoInternetPermission() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
        val perms = info.requestedPermissions?.toList().orEmpty()
        assertFalse(perms.toString(), perms.contains("android.permission.INTERNET"))
        assertTrue(perms.contains("android.permission.RECEIVE_SMS"))
        assertTrue(perms.contains("android.permission.READ_SMS"))
        assertEquals("com.sumitujjwal.kosh", ctx.packageName)
    }
}
