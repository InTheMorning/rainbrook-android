package org.rainbrook.rainbrook.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

internal const val PACKAGE_NAME = "org.musicindex.rainbrook"
private const val TIMEOUT = 30_000L

internal fun MacrobenchmarkScope.mainScreens() {
    for (tab in listOf("Live", "Library", "Search")) {
        requireObject(tab).click()
        device.waitForIdle()
        if (tab == "Search") {
            requireObject("Releases").click()
            check(device.wait(Until.hasObject(releaseRow()), TIMEOUT)) {
                "No release row appeared. Check the network and the saved filter."
            }
        }
        device.findObject(By.scrollable(true))?.apply {
            setGestureMargin(device.displayWidth / 5)
            scroll(Direction.DOWN, 0.5f)
            scroll(Direction.UP, 0.5f)
        }
    }
    val row = checkNotNull(device.wait(Until.findObject(releaseRow()), TIMEOUT)) {
        "No release row appeared. Check the network and the saved filter."
    }
    row.click()
    check(device.wait(Until.hasObject(By.desc("Back")), TIMEOUT)) { "The release page did not open." }
    requireObject("Play")
    device.findObject(By.scrollable(true))?.apply {
        setGestureMargin(device.displayWidth / 5)
        scroll(Direction.DOWN, 0.5f)
    }
}

private fun releaseRow() = By.clazz("android.view.View").clickable(true)
    .hasAncestor(By.scrollable(true))

private fun MacrobenchmarkScope.requireObject(text: String): UiObject2 =
    checkNotNull(device.wait(Until.findObject(By.text(text)), TIMEOUT)) { "Missing screen text: $text" }
