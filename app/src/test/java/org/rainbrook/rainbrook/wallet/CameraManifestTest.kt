package org.rainbrook.rainbrook.wallet

import java.io.File
import android.Manifest
import android.content.pm.PackageManager
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CameraManifestTest {
    @Test fun mergedManifestRequestsCameraWithOptionalHardware() {
        val context = RuntimeEnvironment.getApplication()
        val info = context.packageManager.getPackageInfo(context.packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_CONFIGURATIONS)
        assertTrue(info.requestedPermissions!!.contains(Manifest.permission.CAMERA))
        listOf(PackageManager.FEATURE_CAMERA_ANY, PackageManager.FEATURE_CAMERA).forEach { feature ->
            val camera = info.reqFeatures!!.single { it.name == feature }
            assertEquals(0, camera.flags and android.content.pm.FeatureInfo.FLAG_REQUIRED)
        }
    }

    @Test fun releaseDependenciesHaveNoPlayServicesOrMlKit() {
        val dependencies = File(System.getProperty("rainbrook.releaseDependencies")!!).readText()
        assertTrue(dependencies.contains("androidx.camera:camera-view:1.7.0"))
        assertTrue(dependencies.contains("com.google.zxing:core:3.5.4"))
        listOf("com.google.mlkit", "com.google.android.gms", "camera-mlkit-vision").forEach {
            assertFalse(it, dependencies.contains(it))
        }
        assertFalse(dependencies.contains("FAILED"))
    }
}
