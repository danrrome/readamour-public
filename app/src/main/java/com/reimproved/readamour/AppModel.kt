package com.reimproved.readamour

import android.app.Application
import android.net.Uri
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.util.Locale
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.epub.css.RsProperties
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Color as ReaderColor
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.epub.EpubLayout
import org.readium.r2.shared.publication.presentation.presentation
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.publication.services.search.search

data class SelectedText(val locator: Locator, val context: String, val rect: android.graphics.RectF? = null) { val text get()=locator.text.highlight.orEmpty() }
data class TranslationPopup(val item: SavedText, val loading: Boolean = false, val result: String = "", val error: String = "", val anchor: android.graphics.RectF? = null)

class ReaderSession(val bookId: String, val publication: Publication, val fragment: EpubNavigatorFragment) {
    var positions: List<Locator> = emptyList()
    var ready=false
    var mounted=false
    private var closed=false
    fun closeWhenUnmounted(){if(!mounted && !closed){closed=true;publication.close()}}
    fun release(){mounted=false;closeWhenUnmounted()}
    fun preferences(s: ReadingSettings) = readerPreferences(s)
}
private fun readerPreferences(s: ReadingSettings) = EpubPreferences(
        // Preserve the publication's CSS by default. Custom values stay stored for manual mode.
        fontFamily=if(s.publisherStyles)null else FontFamily(s.font),fontSize=s.size.toDouble(),
        fontWeight=if(s.publisherStyles)null else s.weight.toDouble(),
        lineHeight=if(s.publisherStyles)null else s.line.toDouble(),pageMargins=s.margin.toDouble(),
        paragraphSpacing=if(s.publisherStyles)null else s.paragraph.toDouble(),
        paragraphIndent=if(s.publisherStyles)null else s.indent.toDouble(),
        letterSpacing=if(s.publisherStyles)null else s.letters.toDouble(),
        wordSpacing=if(s.publisherStyles)null else s.words.toDouble(),
        scroll=s.scroll,publisherStyles=s.publisherStyles,columnCount=ColumnCount.ONE,
        backgroundColor=if(s.publisherStyles)null else ReaderColor(android.graphics.Color.parseColor("#faf9fd")),
        textColor=if(s.publisherStyles)null else ReaderColor(android.graphics.Color.parseColor("#322c48")),
        textAlign=if(s.publisherStyles)null else if(s.justify) TextAlign.JUSTIFY else TextAlign.START)

class AppModel(application: Application): AndroidViewModel(application) {
    val db=LibraryDb(application)
    val library=EpubLibrary(application,db)
    val prefs=application.getSharedPreferences("settings",0)
    private val secrets=SecretStore(application)
    private val translator=Translator()
    var books by mutableStateOf(emptyList<Book>()); private set
    var bookmarks by mutableStateOf(emptyList<SavedText>()); private set
    var words by mutableStateOf(emptyList<SavedText>()); private set
    var groups by mutableStateOf(emptyList<String>()); private set
    var tab by mutableStateOf(0)
    var session by mutableStateOf<ReaderSession?>(null); private set
    var selection by mutableStateOf<SelectedText?>(null); private set
    var currentLocator by mutableStateOf<Locator?>(null); private set
    var panels by mutableStateOf(true)
    var readerTopDp by mutableStateOf(0f)
    private var busyOperations by mutableStateOf(0)
    val busy get()=busyOperations>0
    var message by mutableStateOf("")
    var popup by mutableStateOf<TranslationPopup?>(null); private set
    var locale by mutableStateOf(prefs.getString("locale", "en") ?: "en"); private set
    var targetLanguage by mutableStateOf(prefs.getString("targetLanguage", "") ?: ""); private set
    var hasCredential by mutableStateOf(secrets.read().isNotBlank()); private set
    var searchResults by mutableStateOf(emptyList<Locator>()); private set
    var searching by mutableStateOf(false); private set
    var chapterPage by mutableStateOf(1); private set
    var chapterPages by mutableStateOf(1); private set
    private var openJob: Job?=null
    private var readerJob: Job?=null
    private var translationJob: Job?=null
    private var searchJob: Job?=null
    private var translationGeneration=0
    private var selectionGeneration=0
    private var densityBook by mutableStateOf(Book("readamour-density","density.epub","Образец плотности","",settings=ReadingSettings.parse(prefs.getString("densitySettings","{}") ?: "{}")))
    private var densityReturnId: String?=null
    val isDensity get()=session?.bookId=="readamour-density"
    val currentBook get()=if(isDensity)densityBook else books.find { it.id==session?.bookId }
    val language get()=locale.takeUnless { it=="device" } ?: Locale.getDefault().language.takeIf { it in UiText.languages.map { p->p.first } }.orEmpty().ifEmpty { "en" }
    val translationLanguage get()=targetLanguage.ifEmpty { language }
    fun tr(key: String)=UiText.get(getApplication(),language,key)
    init { viewModelScope.launch { reload(); prefs.getString("lastBook",null)?.let { id -> books.find { it.id==id }?.let { open(it,false) } } } }
    private suspend fun reload() {
        val snapshot=withContext(Dispatchers.IO) { Triple(db.books(), db.saved(false), db.saved(true)) to db.groups() }
        books=snapshot.first.first; bookmarks=snapshot.first.second; words=snapshot.first.third; groups=snapshot.second
    }
    fun task(block: suspend () -> Unit) { viewModelScope.launch { try { block() } catch(c: CancellationException){throw c} catch(t: Throwable){message=errorText(t.message.orEmpty())} } }
    fun import(uris: List<Uri>)=task {
        busyOperations++
        try { for(uri in uris) { val book=withContext(Dispatchers.IO){ library.import(uri) }; reload(); if(uris.size==1) open(book) } }
        finally { busyOperations=(busyOperations-1).coerceAtLeast(0) }
    }
    fun open(book: Book, showReader: Boolean=true, destination: Locator?=null) {
        if(session?.bookId==book.id) {
            if(showReader)tab=1
            if(destination!=null)task {
                val active=session ?: return@task
                withTimeout(45000){while(session===active && !active.ready)delay(50)}
                if(session===active && active.ready)active.fragment.go(destination,false)
            }
            return
        }
        openJob?.cancel(); cancelTranslation(true); selection=null
        openJob=viewModelScope.launch {
            busyOperations++
            var opened: Publication?=null
            var created: ReaderSession?=null
            try {
                val pub=withContext(Dispatchers.IO) { library.open(book) }; opened=pub
                val ready=CompletableDeferred<Unit>()
                val factory=EpubNavigatorFactory(pub)
                val config=EpubNavigatorFragment.Configuration(
                    readiumCssRsProperties=RsProperties(overrides=mapOf("--RS__maxLineLength" to "100%")),
                    servedAssets=listOf("fonts/.*"),shouldApplyInsetsPadding=false,
                    selectionActionModeCallback=object: ActionMode.Callback {
                        override fun onCreateActionMode(mode: ActionMode,menu: Menu): Boolean { menu.clear(); menu.add(0,1,0,tr("Перевести")); menu.add(0,2,1,tr("Закладка")); return true }
                        override fun onPrepareActionMode(mode: ActionMode,menu: Menu)=false
                        override fun onActionItemClicked(mode: ActionMode,item: MenuItem): Boolean {
                            task { captureSelection(); if(item.itemId==1) translateSelection() else bookmarkSelection() }; return true
                        }
                        override fun onDestroyActionMode(mode: ActionMode) {}
                    })
                configureFonts(config)
                val fragment=factory.createFragmentFactory(destination ?: parseLocator(book.locator),initialPreferences=readerPreferences(book.settings),configuration=config,
                    paginationListener=object: EpubNavigatorFragment.PaginationListener {
                        override fun onPageChanged(pageIndex: Int,totalPages: Int,locator: Locator) {
                            if(session?.publication===pub){
                                chapterPage=pageIndex+1;chapterPages=totalPages.coerceAtLeast(1)
                                session?.ready=true;ready.complete(Unit)
                            }
                        }
                    })
                    .instantiate(getApplication<Application>().classLoader,EpubNavigatorFragment::class.java.name) as EpubNavigatorFragment
                val next=ReaderSession(book.id,pub,fragment)
                created=next
                next.positions=pub.positions()
                fragment.addInputListener(object: InputListener {
                    override fun onTap(event: TapEvent): Boolean { task {
                        val hit=fragment.evaluateJavascript("(function(){var r=document.caretRangeFromPoint(${event.point.x},${event.point.y});if(!r||r.startContainer.nodeType!==3)return false;var n=r.startContainer,o=r.startOffset;for(var i=Math.max(0,o-1);i<Math.min(n.length,o+1);i++){if(/\\s/.test(n.textContent[i]))continue;var q=document.createRange();q.setStart(n,i);q.setEnd(n,i+1);var b=q.getBoundingClientRect();if(${event.point.x}>=b.left&&${event.point.x}<=b.right&&${event.point.y}>=b.top&&${event.point.y}<=b.bottom)return true;}return false;})()")
                        if(hit!="true" && selection==null && popup==null) panels=!panels
                    }; return true }
                })
                flushPosition()
                readerJob?.cancel()
                session=next; currentLocator=destination ?: parseLocator(book.locator); panels=true
                if(showReader) tab=1
                if(book.id!="readamour-density") prefs.edit().putString("lastBook",book.id).apply()
                withContext(Dispatchers.IO){ db.update(book.copy(lastOpened=System.currentTimeMillis())) }
                reload()
                readerJob=viewModelScope.launch {
                    fragment.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        var previous=""
                        while(true) {
                            if(fragment.isAdded && fragment.view!=null) {
                                val location=fragment.currentLocator.value
                                currentLocator=location
                                val raw=location.toJSON().toString()
                                if(raw!=previous) { previous=raw; withContext(Dispatchers.IO){ db.position(book.id,raw) }; applyExtraStyles() }
                                if(tab==1 && popup==null) captureSelection()
                            }
                            delay(350)
                        }
                    }
                }
                if(pub.metadata.presentation.layout==EpubLayout.FIXED){next.ready=true;ready.complete(Unit)}
                withTimeout(45000){ready.await()}
            } catch(t: TimeoutCancellationException){
                if(session?.publication===opened){readerJob?.cancel();session=null;created?.closeWhenUnmounted()}
                message=errorText("OPEN_TIMEOUT")
            } catch(c: CancellationException){ if(session?.publication!==opened){if(created!=null)created.closeWhenUnmounted()else opened?.close()};throw c }
            catch(t: Throwable){ if(session?.publication!==opened){if(created!=null)created.closeWhenUnmounted()else opened?.close()};message=errorText(t.message.orEmpty()) }
            finally { busyOperations=(busyOperations-1).coerceAtLeast(0) }
        }
    }
    fun flushPosition() {
        val s=session ?: return
        val raw=currentLocator?.toJSON()?.toString() ?: return
        db.position(s.bookId,raw)
    }
    fun recreateReader() {
        val book=currentBook?.copy(locator=currentLocator?.toJSON()?.toString() ?: currentBook!!.locator)
        val showReader=tab==1
        flushPosition();readerJob?.cancel();cancelTranslation(true);selection=null
        session=null;currentLocator=null
        if(book!=null)open(book,showReader)
    }
    suspend fun captureSelection() {
        val active=session ?: return
        val nav=active.fragment
        if(!active.ready || !nav.isAdded || nav.view==null)return
        val generation=selectionGeneration
        val selected=nav.currentSelection()
        if(session!==active || generation!=selectionGeneration)return
        if(selected==null || selected.locator.text.highlight.isNullOrBlank()) { selection=null; return }
        val raw=nav.evaluateJavascript("""(function(){
            var s=window.getSelection();if(!s||!s.rangeCount)return null;
            var r=s.getRangeAt(0),b=r.cloneRange(),a=r.cloneRange();
            function point(n,o){var e=n.nodeType===3?n.parentElement:n;
                var parts=[],cur=e;while(cur&&cur!==document.documentElement){
                    var tag=cur.tagName.toLowerCase(),idx=1,prev=cur.previousElementSibling;
                    while(prev){if(prev.tagName===cur.tagName)idx++;prev=prev.previousElementSibling;}
                    parts.unshift(tag+':nth-of-type('+idx+')');cur=cur.parentElement;
                }parts.unshift('html');
                return {cssSelector:parts.join(' > '),textNodeIndex:n.nodeType===3?Array.prototype.indexOf.call(e.childNodes,n):o,charOffset:n.nodeType===3?o:null};
            }
            var domRange={start:point(r.startContainer,r.startOffset),end:point(r.endContainer,r.endOffset)};
            var signature=JSON.stringify(domRange);
            if(window.__readamourSelection&&window.__readamourSelection.signature===signature)return JSON.stringify(window.__readamourSelection);
            b.selectNodeContents(document.body);b.setEnd(r.startContainer,r.startOffset);
            a.selectNodeContents(document.body);a.setStart(r.endContainer,r.endOffset);
            var result={before:b.toString().slice(-12000),after:a.toString().slice(0,12000),domRange:domRange,signature:signature,href:location.href};
            window.__readamourSelection=result;return JSON.stringify(result);
        })()""")
        val parts=runCatching { JSONObject(JSONTokener(raw ?: "null").nextValue() as String) }.getOrNull()
        val actualPath=parts?.optString("href")?.let{Uri.parse(it).path}.orEmpty()
        val expectedPath=Uri.parse(selected.locator.href.toString()).path.orEmpty().trimStart('/')
        if(actualPath.isNotBlank() && !actualPath.endsWith("/"+expectedPath)){selection=null;return}
        val exact=selected.locator.toJSON()
        parts?.optJSONObject("domRange")?.let { exact.getJSONObject("locations").put("domRange",it) }
        val l=parseLocator(exact.toString()) ?: selected.locator
        val context=TranslationRules.context(parts?.optString("before") ?: l.text.before.orEmpty(),l.text.highlight.orEmpty(),parts?.optString("after") ?: l.text.after.orEmpty())
        if(session===active && generation==selectionGeneration)selection=SelectedText(l,context,selected.rect)
    }
    fun clearSelection() {
        selectionGeneration++
        session?.takeIf{it.ready && it.fragment.isAdded}?.fragment?.clearSelection()
        selection=null
    }
    fun bookmarkSelection()=task {
        if(isDensity) return@task
        val selected=selection ?: return@task
        val id=session?.bookId ?: return@task
        val generation=translationGeneration
        withContext(Dispatchers.IO) { db.save(SavedText(UUID.randomUUID().toString(),id,selected.text,selected.locator.toJSON().toString(),selected.context,"","",System.currentTimeMillis()),false) }
        if(generation==translationGeneration && session?.bookId==id && selection?.locator==selected.locator){cancelTranslation(true);clearSelection()}
        reload(); decorate(); message=tr("Закладка сохранена")
    }
    suspend fun decorate(expected: ReaderSession?=session) {
        val s=expected ?: return
        if(session!==s || !s.ready || !s.fragment.isAdded || s.fragment.view==null || !s.fragment.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))return
        s.fragment.applyDecorations(bookmarks.filter { it.bookId==s.bookId }.mapNotNull { b -> parseLocator(b.locator)?.let { Decoration(b.id,it,Decoration.Style.Underline(0xff6c5099.toInt())) } },"readamour.bookmarks")
    }
    fun updateBook(book: Book)=task {
        val rebuildNavigator=session?.bookId==book.id && currentBook?.settings?.scroll!=book.settings.scroll
        if(book.id=="readamour-density") {
            densityBook=book;prefs.edit().putString("densitySettings",book.settings.json()).apply()
            if(rebuildNavigator)recreateReader()
            else {session?.fragment?.submitPreferences(session!!.preferences(book.settings));delay(150);applyExtraStyles()}
            return@task
        }
        val location=if(session?.bookId==book.id)currentLocator?.toJSON()?.toString() else null
        withContext(Dispatchers.IO){
            val stored=db.books().firstOrNull{it.id==book.id}
            db.update(book.copy(locator=location ?: stored?.locator ?: book.locator,lastOpened=maxOf(book.lastOpened,stored?.lastOpened ?: 0)))
        }; reload()
        if(session?.bookId==book.id) {
            // Rebuilding at the saved locator avoids Readium retaining an unloaded page after a flow-mode switch.
            if(rebuildNavigator)recreateReader()
            else {session?.fragment?.submitPreferences(session!!.preferences(book.settings));delay(150);applyExtraStyles()}
        }
    }
    fun density()=task {
        if(!isDensity) densityReturnId=session?.bookId
        withContext(Dispatchers.IO) {
            val file=File(getApplication<Application>().filesDir,"samples/density.epub")
            file.parentFile!!.mkdirs()
            if(!file.exists()) getApplication<Application>().assets.open("density.epub").use{input->file.outputStream().use{input.copyTo(it)}}
        }
        open(densityBook)
    }
    fun returnFromDensity(){books.find{it.id==densityReturnId}?.let{open(it)}}
    fun addGroup(name: String)=task { withContext(Dispatchers.IO){ db.addGroup(name) }; reload() }
    fun setCover(book: Book, uri: Uri?)=task {
        val updated=withContext(Dispatchers.IO){ if(uri==null) book.copy(cover="${book.id}.jpg") else library.customCover(book,uri) }
        updateBook(updated)
    }
    suspend fun applyExtraStyles(expected: ReaderSession?=session) {
        val active=expected ?: return
        val nav=active.fragment
        if(session!==active || !active.ready || !nav.isAdded || nav.view==null || !nav.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))return
        if(active.publication.metadata.presentation.layout==EpubLayout.FIXED)return
        val s=currentBook?.settings ?: return
        // Scroll mode in this pinned Readium version also sets a body-level 40rem cap.
        nav.evaluateJavascript("(function(){if(document.body.style.getPropertyValue('--RS__maxLineLength')!=='100%'||document.body.style.getPropertyPriority('--RS__maxLineLength')!=='important')document.body.style.setProperty('--RS__maxLineLength','100%','important');var e=document.getElementById('readamour-extra');if(!e){e=document.createElement('style');e.id='readamour-extra';document.head.appendChild(e);}var css=${s.publisherStyles}? '':'body{padding-top:${s.top}px!important;padding-bottom:${s.bottom}px!important}'+(${s.compactHeading}? 'h1,h2,h3{margin-block:.35em!important;font-size:1.15em!important}':'');if(e.textContent!==css)e.textContent=css;})()")
    }
    fun configure(locale: String, language: String, credential: String?) {
        cancelTranslation(true)
        this.locale=locale; targetLanguage=language
        prefs.edit().putString("locale",locale).putString("targetLanguage",language).remove("model").remove("endpoint").apply()
        if(BuildConfig.PERSONAL_KEY && credential!=null) {
            secrets.write(credential.trim()); hasCredential=credential.isNotBlank()
        }
    }
    fun translateSelection() {
        if(isDensity) return
        val selected=selection ?: return
        val book=currentBook ?: return
        startTranslation(SavedText(UUID.randomUUID().toString(),book.id,selected.text,selected.locator.toJSON().toString(),selected.context,"",translationLanguage,System.currentTimeMillis()),anchor=selected.rect)
    }
    fun startTranslation(item: SavedText, saveResult: Boolean=false, anchor: android.graphics.RectF?=null) {
        cancelTranslation(true)
        val generation=translationGeneration
        popup=TranslationPopup(item,loading=true,anchor=anchor)
        translationJob=viewModelScope.launch {
            try {
                val book=books.find { it.id==item.bookId }
                val input=TranslationInput(item.text,item.context,item.language,book?.title.orEmpty(),TranslationRules.wordCount(item.text)<=4)
                // Store users receive a per-installation credential automatically. The provider key never reaches Android.
                val credential=secrets.read().ifBlank {
                    if(BuildConfig.PERSONAL_KEY) "" else translator.register().also { secrets.write(it); hasCredential=true }
                }
                val result=translator.translate(input,credential)
                if(generation!=translationGeneration) return@launch
                popup=TranslationPopup(item,result=result,anchor=anchor)
                if(saveResult) { withContext(Dispatchers.IO){ db.translated(item.id,result,item.language) }; reload() }
            } catch(c: CancellationException){throw c}
            catch(t: Throwable){if(generation==translationGeneration) popup=TranslationPopup(item,error=errorText(t.message.orEmpty()),anchor=anchor)}
        }
    }
    fun cancelTranslation(close: Boolean=false) {
        translationGeneration++; translationJob?.cancel(); translationJob=null
        popup=if(close) null else popup?.copy(loading=false,error=tr("Перевод отменён"))
    }
    fun savePopup()=task {
        val p=popup ?: return@task
        val generation=translationGeneration
        withContext(Dispatchers.IO){ db.save(p.item.copy(translation=p.result),true) }
        if(generation==translationGeneration && popup?.item?.id==p.item.id){cancelTranslation(true);clearSelection()}
        reload(); message=tr("Сохранено")
    }
    fun translateMissing()=task {
        for(item in words.filter { it.translation.isBlank() }) {
            startTranslation(item.copy(language=translationLanguage),true)
            val running=translationJob; running?.join()
            if(popup?.error?.isNotBlank()==true || running?.isCancelled==true) break
        }
    }
    fun delete(item: SavedText, word: Boolean)=task { withContext(Dispatchers.IO){db.deleteSaved(item.id,word)}; reload(); decorate() }
    fun go(item: SavedText) { books.find { it.id==item.bookId }?.let { open(it,true,parseLocator(item.locator)) } }
    fun search(query: String) {
        searchJob?.cancel(); searchResults=emptyList()
        val pub=session?.publication ?: return
        if(query.isBlank()) return
        searchJob=viewModelScope.launch {
            searching=true
            try { withContext(Dispatchers.Default) {
                val it=pub.search(query) ?: return@withContext
                try { val found=mutableListOf<Locator>(); while(found.size<500) {
                    val page=it.next().getOrElse { error("SEARCH_ERROR") } ?: break
                    found+=page.locators
                    withContext(Dispatchers.Main){ searchResults=found.toList() }
                } } finally { it.close() }
            } } catch(c: CancellationException){throw c} catch(t: Throwable){message=errorText(t.message.orEmpty())}
            finally { searching=false }
        }
    }
    fun stopSearch() { searchJob?.cancel(); searching=false }
    fun errorText(code: String)=tr(when(code) {
        "KEY_REQUIRED"->if(BuildConfig.PERSONAL_KEY) "Введите ключ OpenAI в настройках" else "Перевод недоступен"
        "SERVER_REQUIRED"->"Настройте адрес сервера HTTPS"; "MODEL_REQUIRED"->"Укажите модель OpenAI"
        "NETWORK_ERROR"->"Для перевода нужен интернет. Проверьте подключение и попробуйте снова"
        "AUTH_ERROR"->if(BuildConfig.PERSONAL_KEY) "Проверьте ключ или доступ к серверу" else "Перевод недоступен"; "RATE_LIMIT"->"Лимит запросов или средств. Попробуйте позже"
        "EPUB_ONLY"->"Сейчас поддерживается только EPUB"; "BOOK_TOO_LARGE"->"Книга слишком большая"
        "TRUNCATED_RESPONSE"->"Ответ неполный. Выделите более короткий фрагмент"
        "SERVICE_ERROR"->"Перевод недоступен"
        else->"Не удалось выполнить действие. Попробуйте снова"
    })
    override fun onCleared() { readerJob?.cancel();session?.closeWhenUnmounted();db.close();super.onCleared() }
}
