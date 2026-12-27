package my.edu.um.rainready

import my.edu.um.rainready.data.NO_INTERNET_MESSAGE
import my.edu.um.rainready.model.LocalizedReportError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LocalizedReportErrorTest {

    @Test
    fun allKnownReportRepositoryErrorsMapToDistinctResources() {
        val messages = listOf(
            "Please sign in with your UM email first.",
            "Only verified @siswa.um.edu.my or @um.edu.my emails can report.",
            "Invalid zone ID: Z99",
            "Location is outside Universiti Malaya campus bounds.",
            "Attach 1 to 3 blurred photos before submitting.",
            "Daily limit reached (5 reports per day). Delete an older report to free a slot.",
            "A report was already posted for this zone in the last hour.",
            "Sign in with your UM email to confirm.",
            "Only verified @siswa.um.edu.my or @um.edu.my emails can confirm.",
            "Report not found.",
            "You have already confirmed this report.",
            "This report has already been marked fixed.",
            "Sign in with your UM email to flag a photo.",
            "You have already flagged this report.",
            NO_INTERNET_MESSAGE,
        )

        val mappedIds = messages.map { msg ->
            LocalizedReportError.stringResFor(msg).also { id ->
                assertNotNull("Expected mapping for '$msg'", id)
            }!!
        }
        assertEquals(messages.size, mappedIds.toSet().size)
        assertNull(LocalizedReportError.stringResFor(null))
        assertNull(LocalizedReportError.stringResFor("   "))
        assertNull(LocalizedReportError.stringResFor("Some unexpected network timeout"))
    }

    @Test
    fun englishAndMalayStringsDefineDistinctReportErrorTexts() {
        val en = loadStringsXml(File("src/main/res/values/strings.xml"))
        val ms = loadStringsXml(File("src/main/res/values-ms/strings.xml"))
        val keys = listOf(
            "report_err_no_internet",
            "report_err_outside_um",
            "report_err_outside_zones",
            "report_err_sign_in_report",
            "report_err_um_email_report",
            "report_err_invalid_zone",
            "report_err_attach_photos",
            "report_err_daily_limit",
            "report_err_hourly_zone_limit",
            "report_err_sign_in_confirm",
            "report_err_um_email_confirm",
            "report_err_not_found",
            "report_err_already_confirmed",
            "report_err_already_fixed",
            "report_err_sign_in_flag",
            "report_err_already_flagged",
        )

        keys.forEach { key ->
            val enText = en[key]
            val msText = ms[key]
            assertNotNull("Missing EN string for $key", enText)
            assertNotNull("Missing BM string for $key", msText)
            assertNotEquals("BM string should differ from EN for $key", enText, msText)
        }
    }

    private fun loadStringsXml(file: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = mutableMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i)
            val name = el.attributes?.getNamedItem("name")?.nodeValue ?: continue
            map[name] = el.textContent.orEmpty()
        }
        return map
    }
}
