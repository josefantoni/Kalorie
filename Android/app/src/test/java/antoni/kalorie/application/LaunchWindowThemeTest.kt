package antoni.kalorie.application

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LaunchWindowThemeTest {

    // MARK: - Tests

    @Test
    fun lightLaunchWindow_matchesComposeBackground() {
        val launchWindow = windowBackgroundColor(resourceFile("values/colors.xml"))

        assertEquals(lightColorScheme().background, launchWindow)
    }

    @Test
    fun darkLaunchWindow_matchesComposeBackground() {
        val launchWindow = windowBackgroundColor(resourceFile("values-night/colors.xml"))

        assertEquals(darkColorScheme().background, launchWindow)
    }

    @Test
    fun darkTheme_inheritsDarkParent_soSystemWindowIsNotLight() {
        val parent = themeParent(resourceFile("values-night/themes.xml"))

        assertEquals("@android:style/Theme.Material.NoActionBar", parent)
    }

    @Test
    fun lightTheme_inheritsLightParent_soSystemWindowIsNotDark() {
        val parent = themeParent(resourceFile("values/themes.xml"))

        assertEquals("@android:style/Theme.Material.Light.NoActionBar", parent)
    }

    @Test
    fun manifest_appliesKalorieThemeToApplication() {
        val manifest = File("src/main/AndroidManifest.xml").readText()

        assertTrue(manifest.contains("android:theme=\"@style/Theme.Kalorie\""))
    }

    // MARK: - Functions

    private fun resourceFile(path: String): File = File("src/main/res/$path")

    private fun windowBackgroundColor(colors: File): Color {
        val hex = colorValue(colors, "window_background").removePrefix("#")
        return Color(java.lang.Long.parseLong("FF$hex", 16))
    }

    private fun colorValue(file: File, name: String): String {
        val element = elementNamed(file, "color", name)
        return element.textContent.trim()
    }

    private fun themeParent(themes: File): String {
        val style = elementNamed(themes, "style", "Theme.Kalorie")
        return style.getAttribute("parent")
    }

    private fun elementNamed(file: File, tag: String, name: String): Element {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val elements = document.getElementsByTagName(tag)
        return (0 until elements.length)
            .map { elements.item(it) as Element }
            .first { it.getAttribute("name") == name }
    }
}
