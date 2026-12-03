package com.reimproved.readamour

import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real EPUB/CSS checks and deterministic preview books, restricted to an isolated emulator. */
@RunWith(AndroidJUnit4::class)
class BookStylesIntegrationTest {
    private fun fixture(context: android.content.Context, letter: String): File {
        val file=File(context.cacheDir,"library-style-$letter.epub")
        ZipOutputStream(file.outputStream()).use { zip ->
            fun entry(name: String,text: String,stored: Boolean=false) {
                val bytes=text.toByteArray(Charsets.UTF_8)
                val item=ZipEntry(name).apply { time=0 }
                if(stored){item.method=ZipEntry.STORED;item.size=bytes.size.toLong();item.crc=CRC32().apply{update(bytes)}.value}
                zip.putNextEntry(item);zip.write(bytes);zip.closeEntry()
            }
            entry("mimetype","application/epub+zip",true)
            entry("META-INF/container.xml","""<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="EPUB/package.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""")
            entry("EPUB/package.opf","""<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="uid">urn:readamour:style-fixture-$letter</dc:identifier><dc:title>Library Sample $letter</dc:title><dc:creator>Readamour</dc:creator><dc:language>en</dc:language><meta property="dcterms:modified">2026-12-02T00:00:00Z</meta></metadata><manifest><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/><item id="chapter" href="chapter.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="chapter"/></spine></package>""")
            entry("EPUB/nav.xhtml","""<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>Contents</title></head><body><nav epub:type="toc"><ol><li><a href="chapter.xhtml">Library Sample $letter</a></li></ol></nav></body></html>""")
            entry("EPUB/chapter.xhtml","""<html xmlns="http://www.w3.org/1999/xhtml"><head><title>Library Sample $letter</title><style>body{background:#f8f6f0}h1{text-align:center;font-size:1.6em}p{font-family:Georgia,serif;font-size:1.1em;line-height:1.8;text-indent:2em;font-style:italic}</style></head><body><h1>Library Sample $letter</h1><p id="sample">This English EPUB is an original Readamour layout fixture. Its own stylesheet defines an italic paragraph with a particular line height and first-line indent. <strong id="bold">Bold emphasis remains meaningful.</strong> A centered heading is independent from the body text.</p></body></html>""")
        }
        return file
    }
    private suspend fun dom(model: AppModel): JSONObject = withContext(Dispatchers.Main) {
        val raw=model.session!!.fragment.evaluateJavascript("""(function(){var p=document.getElementById('sample');if(!p)return '{}';var s=getComputedStyle(p),h=getComputedStyle(document.querySelector('h1'));return JSON.stringify({view:document.documentElement.style.getPropertyValue('--USER__view'),viewport:innerWidth,width:p.getBoundingClientRect().width,font:s.fontFamily,italic:s.fontStyle,line:parseFloat(s.lineHeight)/parseFloat(s.fontSize),indent:parseFloat(s.textIndent)/parseFloat(s.fontSize),heading:h.textAlign,bold:getComputedStyle(document.getElementById('bold')).fontWeight});})()""")
        JSONObject(JSONTokener(raw ?: "\"{}\"").nextValue() as String)
    }
    private suspend fun awaitDom(model: AppModel,description: String,check: (JSONObject)->Boolean): JSONObject {
        Log.i("ReadamourStyleTest",description)
        var last=JSONObject()
        return withTimeout(40_000) {
            while(true){
                last=runCatching{withTimeout(4_000){dom(model)}}.getOrDefault(JSONObject())
                if(check(last)){Log.i("ReadamourStyleTest", "Passed: $description: $last");return@withTimeout last}
                delay(250)
            }
            @Suppress("UNREACHABLE_CODE") last
        }
    }
    @Test fun retainedPublisherStylesResponsiveWidthAndManualMode()=runBlocking {
        assumeTrue("Isolated emulator only",Build.HARDWARE in listOf("ranchu","goldfish"))
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val legacy=ReadingSettings.parse("""{"font":"Georgia","size":1.3,"line":1.9,"margin":0.7}""")
        assertTrue(legacy.publisherStyles)
        assertEquals("Georgia",legacy.font);assertEquals(1.9f,legacy.line)
        assertEquals(legacy,ReadingSettings.parse(legacy.json()))
        assertFalse(ReadingSettings.parse(legacy.copy(publisherStyles=false).json()).publisherStyles)
        val scenario=ActivityScenario.launch(MainActivity::class.java)
        lateinit var model: AppModel
        scenario.onActivity { model=ViewModelProvider(it)[AppModel::class.java] }
        try {
            withContext(Dispatchers.Main){model.configure("en","en",null)}
            withContext(Dispatchers.Main){model.import(listOf(Uri.fromFile(fixture(context,"A"))))}
            withTimeout(60_000) {
                while(withContext(Dispatchers.Main){model.busy || model.session?.ready!=true || model.currentBook?.title!="Library Sample A"})delay(250)
            }
            val book=withContext(Dispatchers.Main){model.currentBook!!}
            assertEquals("Library Sample A",book.title)
            withContext(Dispatchers.Main){model.updateBook(book.copy(settings=ReadingSettings()))}
            val original=awaitDom(model,"Original CSS and full-width page") {
                it.optString("view").contains("readium-paged-on") && it.optString("italic")=="italic" && it.optString("font").contains("Georgia") &&
                abs(it.optDouble("line")-1.8)<.08 && abs(it.optDouble("indent")-2.0)<.08 &&
                it.optDouble("width")>it.optDouble("viewport")*.8
            }
            assertEquals("center",original.getString("heading"))
            assertTrue(original.getString("bold").toInt()>=600)
            withContext(Dispatchers.Main){model.updateBook(model.currentBook!!.copy(settings=ReadingSettings(publisherStyles=false,line=1.25f)))}
            awaitDom(model,"Manual mode applies its own font and spacing") {
                it.optString("font").contains("Literata") && abs(it.optDouble("line")-1.25)<.08
            }
            withContext(Dispatchers.Main){model.updateBook(model.currentBook!!.copy(settings=ReadingSettings(scroll=true)))}
            awaitDom(model,"Scroll mode retains book styles and uses available width") {
                it.optString("view").contains("readium-scroll-on") && it.optString("font").contains("Georgia") && abs(it.optDouble("line")-1.8)<.08 &&
                it.optDouble("width")>it.optDouble("viewport")*.8
            }
            withContext(Dispatchers.Main){model.updateBook(model.currentBook!!.copy(settings=ReadingSettings()))}
            awaitDom(model,"Publisher CSS is restored after switching back") { it.optString("view").contains("readium-paged-on") && abs(it.optDouble("indent")-2.0)<.08 }
            withContext(Dispatchers.Main){model.import(listOf(Uri.fromFile(fixture(context,"B")),Uri.fromFile(fixture(context,"C"))))}
            withTimeout(60_000) {
                while(withContext(Dispatchers.Main){model.busy || model.books.none{it.title=="Library Sample C"}})delay(250)
            }
            withContext(Dispatchers.Main){model.tab=0}
            val device=UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            val search=device.wait(Until.findObject(By.clazz("android.widget.EditText")),10_000)
            assertNotNull("Library search is available",search)
            search.text="Library Sample"
            device.wait(Until.findObject(By.text("Last opened")),10_000).click()
            device.wait(Until.findObject(By.text("Title")),5_000).click()
            device.waitForIdle()
            val cards=listOf("A","B","C").map { letter ->
                device.wait(Until.hasObject(By.text("Library Sample $letter")),10_000)
                // The reader stays mounted behind the shelf; select the shelf's metadata label.
                device.findObjects(By.text("Library Sample $letter")).map{it.visibleBounds}.maxBy{it.centerY()}
            }
            Log.i("ReadamourStyleTest","Shelf label bounds: $cards")
            assertTrue("Three cards are ordered left to right",cards[0].centerX()<cards[1].centerX() && cards[1].centerX()<cards[2].centerX())
            assertTrue("Three cards share one row",cards.maxOf{it.centerY()}-cards.minOf{it.centerY()}<60)
        } finally { scenario.close() }
    }
}
