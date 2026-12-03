package com.reimproved.readamour

import android.net.Uri
import android.os.Bundle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.publication.Link

@RunWith(AndroidJUnit4::class)
class ReaderIntegrationTest {
    private fun flatten(links: List<Link>): List<Link> = links.flatMap { listOf(it)+flatten(it.children) }
    private suspend fun eventually(seconds: Int=40, label: String="application state", condition: ()->Boolean) {
        repeat(seconds*4) { if(withContext(Dispatchers.Main){condition()}) return; delay(250) }
        fail("Timed out waiting for "+label)
    }
    @Test fun realEpubSelectionBookmarksAndPersistentData()=runBlocking {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val source=File(context.cacheDir,"alice-test.epub")
        // Give this unchanged book content a unique test archive identity. Tests must not
        // reuse annotations from another run or modify a user's original edition.
        ZipInputStream(instrumentation.context.assets.open("alice.epub")).use { input ->
            ZipOutputStream(source.outputStream()).use { output ->
                while(true){
                    val entry=input.nextEntry ?: break
                    val fresh=ZipEntry(entry.name)
                    if(entry.name=="mimetype"){
                        val bytes=input.readBytes();fresh.method=ZipEntry.STORED;fresh.size=bytes.size.toLong();fresh.crc=CRC32().apply{update(bytes)}.value
                        output.putNextEntry(fresh);output.write(bytes)
                    }else{output.putNextEntry(fresh);input.copyTo(output)}
                    output.closeEntry();input.closeEntry()
                }
                output.putNextEntry(ZipEntry("META-INF/readamour-integration.id"));output.write(UUID.randomUUID().toString().toByteArray());output.closeEntry()
            }
        }
        val scenario=ActivityScenario.launch(MainActivity::class.java)
        lateinit var model: AppModel
        scenario.onActivity { model=ViewModelProvider(it)[AppModel::class.java] }
        withContext(Dispatchers.Main){model.configure("ru","ru","");if(!BuildConfig.PERSONAL_KEY)SecretStore(context).write("test-invalid-device-credential");model.import(listOf(Uri.fromFile(source)))}
        eventually(90,"EPUB reader"){model.session?.fragment?.view!=null && model.session?.ready==true && !model.busy}
        assertTrue(model.books.isNotEmpty())
        val book=withContext(Dispatchers.Main){model.currentBook!!}
        assertTrue(book.title.isNotBlank())
        assertEquals(1f,book.settings.size)
        assertTrue(withContext(Dispatchers.Main){model.session!!.publication.tableOfContents.isNotEmpty()})
        withContext(Dispatchers.Main){
            val active=model.session!!
            val link=flatten(active.publication.tableOfContents).first { it.title?.contains("Down",true)==true }
            val navigated=active.fragment.go(link,false)
            instrumentation.sendStatus(2,Bundle().apply{putString("stream","NAV target=${link.href} result=$navigated current=${active.fragment.currentLocator.value.href} model=${model.currentLocator?.href} lifecycle=${active.fragment.lifecycle.currentState} tab=${model.tab} book=${active.bookId}\n")})
        }
        try {
            eventually(label="chapter one location"){model.currentLocator?.href?.toString()?.endsWith("chapter-1.xhtml")==true}
        } catch(failure: AssertionError) {
            withContext(Dispatchers.Main){
                val active=model.session
                instrumentation.sendStatus(2,Bundle().apply{putString("stream","NAV final navigator=${active?.fragment?.currentLocator?.value?.href} model=${model.currentLocator?.href} lifecycle=${active?.fragment?.lifecycle?.currentState} ready=${active?.ready} busy=${model.busy} tab=${model.tab}\n")})
            }
            throw failure
        }
        var exact=""
        repeat(30){
            if(exact.isBlank()) {
                withContext(Dispatchers.Main){
                    model.session!!.fragment.evaluateJavascript("""(function(){var ps=Array.from(document.querySelectorAll('p'));var p=ps.find(function(e){return e.textContent.length>120;});if(!p)return false;var w=document.createTreeWalker(p,NodeFilter.SHOW_TEXT),n;while(n=w.nextNode()){if(n.textContent.trim().length>35){var start=n.textContent.search(/\S/),r=document.createRange();r.setStart(n,start);r.setEnd(n,Math.min(n.length,start+25));var s=window.getSelection();s.removeAllRanges();s.addRange(r);return true;}}return false;})()""")
                    model.captureSelection(); exact=model.selection?.locator?.toJSON()?.toString().orEmpty()
                }
                delay(500)
            }
        }
        assertTrue("A real EPUB passage can be selected",exact.isNotBlank())
        assertNotNull(JSONObject(exact).getJSONObject("locations").optJSONObject("domRange"))
        assertTrue(JSONObject(exact).getString("href").endsWith("chapter-1.xhtml"))
        val selected=withContext(Dispatchers.Main){model.selection!!.text}
        val previousTranslation=withContext(Dispatchers.Main){model.words.firstOrNull{it.bookId==book.id && it.text==selected}?.translation.orEmpty()}
        withContext(Dispatchers.Main){model.bookmarkSelection()}
        eventually(label="bookmark and cleared selection") { model.bookmarks.any{it.bookId==book.id && it.text==selected} && model.selection==null }
        val bookmark=withContext(Dispatchers.Main){model.bookmarks.first{it.bookId==book.id && it.text==selected}}
        withContext(Dispatchers.Main){model.updateBook(model.currentBook!!.copy(settings=book.settings.copy(size=1.5f,line=1.7f)))}
        eventually(label="book reading settings"){model.currentBook?.settings?.size==1.5f}
        withContext(Dispatchers.Main){
            val link=flatten(model.session!!.publication.tableOfContents).first{it.title?.contains("Pool",true)==true}
            model.session!!.fragment.go(link,false)
        }
        eventually(label="chapter two location"){model.currentLocator?.href?.toString()?.endsWith("chapter-2.xhtml")==true}
        withContext(Dispatchers.Main){model.go(bookmark)}
        eventually(label="bookmark chapter restored"){model.currentLocator?.href==bookmark.let{parseLocator(it.locator)!!.href}}
        delay(800)
        assertEquals(anchorKey(exact),anchorKey(bookmark.locator))
        withContext(Dispatchers.Main){
            val range=JSONObject(bookmark.locator).getJSONObject("locations").getJSONObject("domRange")
            val raw=model.session!!.fragment.evaluateJavascript("""(function(){var d=$range;function n(p){return document.querySelector(p.cssSelector).childNodes[p.textNodeIndex];}var r=document.createRange();r.setStart(n(d.start),d.start.charOffset);r.setEnd(n(d.end),d.end.charOffset);var b=r.getBoundingClientRect();return JSON.stringify({text:r.toString(),visible:b.top>=-1&&b.bottom<=innerHeight+1});})()""")
            val actual=JSONObject(org.json.JSONTokener(raw!!).nextValue() as String)
            assertEquals(selected,actual.getString("text"));assertTrue("Bookmarked text visible after font change",actual.getBoolean("visible"))
        }
        withContext(Dispatchers.Main){model.startTranslation(bookmark.copy(language="ru"))}
        eventually(label="first translation error"){model.popup?.error?.isNotBlank()==true}
        withContext(Dispatchers.Main){model.savePopup()}
        eventually(label="saved word"){model.words.any{it.bookId==book.id && it.text==selected}}
        assertEquals(previousTranslation,withContext(Dispatchers.Main){model.words.first{it.bookId==book.id && it.text==selected}.translation})
        assertEquals(1,withContext(Dispatchers.Main){model.bookmarks.count{it.bookId==book.id && it.text==selected}})
        withContext(Dispatchers.Main){model.startTranslation(bookmark.copy(language="ru"))}
        eventually(label="second translation error"){model.popup?.error?.isNotBlank()==true}
        withContext(Dispatchers.Main){model.savePopup()}
        eventually(label="completed word save"){model.popup==null}
        assertEquals(1,withContext(Dispatchers.Main){model.words.count{it.bookId==book.id && it.text==selected}})
        withContext(Dispatchers.Main){model.flushPosition()}
        val reopened=LibraryDb(context)
        assertTrue(reopened.books().first{it.id==book.id}.locator.isNotBlank())
        assertEquals(1.5f,reopened.books().first{it.id==book.id}.settings.size)
        assertTrue(reopened.saved(false).any{it.text==selected})
        assertTrue(reopened.saved(true).any{it.text==selected})
        reopened.close()
        val storedWord=withContext(Dispatchers.Main){model.words.first{it.bookId==book.id && it.text==selected}}
        withContext(Dispatchers.IO){model.db.save(storedWord.copy(language="uk",translation="Test translation"),true)}
        assertEquals(1,model.db.saved(true).count{it.bookId==book.id && it.text==selected})
        scenario.recreate()
        eventually(60,"recreated reader"){model.session?.fragment?.view!=null && model.session?.ready==true && !model.busy}
        assertEquals(book.id,withContext(Dispatchers.Main){model.currentBook?.id})
        assertEquals(1.5f,withContext(Dispatchers.Main){model.currentBook!!.settings.size})
        assertEquals(parseLocator(bookmark.locator)!!.href,withContext(Dispatchers.Main){model.currentLocator!!.href})
        scenario.close()
        if(!BuildConfig.PERSONAL_KEY)SecretStore(context).write("")
    }
    @Test fun serviceTranslationWithoutUserSetup()=runBlocking {
        assumeTrue(!BuildConfig.PERSONAL_KEY && InstrumentationRegistry.getArguments().getString("realService")=="true")
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        SecretStore(context).write("")
        val scenario=ActivityScenario.launch(MainActivity::class.java)
        lateinit var model: AppModel
        scenario.onActivity { model=ViewModelProvider(it)[AppModel::class.java] }
        eventually(60,"restored test library"){model.books.isNotEmpty() && !model.busy}
        val book=withContext(Dispatchers.Main){model.books.first()}
        val item=SavedText(UUID.randomUUID().toString(),book.id,"bank",book.locator,
            "Alice was beginning to get very tired of sitting by her sister on the bank, and of having nothing to do.","","ru",System.currentTimeMillis())
        try {
            withContext(Dispatchers.Main){model.startTranslation(item)}
            eventually(100,"automatic access and real service translation"){model.popup?.loading==false}
            val popup=withContext(Dispatchers.Main){model.popup!!}
            assertTrue("Real translation failed",popup.error.isBlank())
            assertTrue(popup.result.contains("берег",ignoreCase=true))
            val token=SecretStore(context).read()
            assertTrue("Automatic credential persisted",token.isNotBlank())
            withContext(Dispatchers.Main){model.savePopup()}
            eventually(label="saved real translation"){model.words.any{it.id==item.id && it.translation==popup.result}}
            assertEquals(token,SecretStore(context).read())
        } finally {
            withContext(Dispatchers.Main){model.words.firstOrNull{it.id==item.id}?.let{model.delete(it,true)}}
            SecretStore(context).write("")
            scenario.close()
        }
    }
    @Test fun personalRequestsUseOwnedPolicyWithoutBackend()=runBlocking {
        assumeTrue(BuildConfig.PERSONAL_KEY)
        val requests=mutableListOf<JSONObject>()
        val client=OkHttpClient.Builder().addInterceptor { chain ->
            val outgoing=chain.request()
            assertEquals("https://api.openai.com/v1/chat/completions",outgoing.url.toString())
            assertEquals("Bearer test-only-not-real",outgoing.header("Authorization"))
            val buffer=okio.Buffer();outgoing.body!!.writeTo(buffer)
            requests+=JSONObject(buffer.readUtf8())
            val answer=JSONObject().put("choices",JSONArray().put(JSONObject().put("finish_reason","stop")
                .put("message",JSONObject().put("content","берег"))))
            Response.Builder().request(outgoing).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(answer.toString().toResponseBody("application/json".toMediaType())).build()
        }.build()
        val translator=Translator(client)
        assertEquals("берег",translator.translate(TranslationInput("bank","On the bank of the river.","ru","Private book title",true),"test-only-not-real"))
        translator.translate(TranslationInput("Alice was sitting by her sister.","Do not send this surrounding context.","ru","Private book title",false),"test-only-not-real")
        for (body in requests) {
            assertEquals("gpt-6-luna",body.getString("model"))
            assertEquals("none",body.getString("reasoning_effort"))
            assertEquals(1200,body.getInt("max_completion_tokens"))
            assertFalse(body.toString().contains("Private book title"))
        }
        val shortData=JSONObject(requests[0].getJSONArray("messages").getJSONObject(1).getString("content"))
        val longData=JSONObject(requests[1].getJSONArray("messages").getJSONObject(1).getString("content"))
        assertEquals("On the bank of the river.",shortData.getString("context"))
        assertFalse(longData.has("context"))
        assertTrue(requests[0].getJSONArray("messages").getJSONObject(0).getString("content").contains("Fictional names"))
    }
    @Test fun encryptedCredentialSurvivesStoreRecreation() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val fake="test-only-not-an-openai-key"
        SecretStore(context).write(fake)
        assertEquals(fake,SecretStore(context).read())
        val raw=context.getSharedPreferences("credentials",0).getString("encrypted","").orEmpty()
        assertFalse(raw.contains(fake))
        if(InstrumentationRegistry.getArguments().getString("retainTestKey")!="true") SecretStore(context).write("")
    }
    @Test fun credentialSurvivesSignedAppUpdate() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("checkUpdate")=="true")
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("test-only-not-an-openai-key",SecretStore(context).read())
        SecretStore(context).write("")
    }
}
