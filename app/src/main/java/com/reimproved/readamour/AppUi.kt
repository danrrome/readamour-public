@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.reimproved.readamour

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentContainerView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.awaitCancellation
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator

// Scale the application chrome, never the EPUB viewport or its CSS preferences.
private val LocalUiScale = staticCompositionLocalOf { 1f }
private val Int.uiSp: TextUnit @Composable @ReadOnlyComposable get() = (this * LocalUiScale.current).sp

private val Background=Color(0xffeeebf6)
private val Paper=Color(0xfffaf9fd)
private val Ink=Color(0xff322c48)
private val Muted=Color(0xff736884)
private val Accent=Color(0xff6c5099)
private val Line=Color(0xffd6cce5)
private val Wash=Color(0xffe6dbf4)

@Composable private fun bookFont(name: String): FontFamily {
    val context=LocalContext.current
    return remember(name){FontFamily(android.graphics.Typeface.createFromAsset(context.assets,"fonts/"+(bookFontFiles[name] ?: "Literata.ttf")))}
}

@Composable fun ReadamourApp(m: AppModel, activity: MainActivity) {
    var settings by remember { mutableStateOf(false) }
    val snack=remember { SnackbarHostState() }
    // This variable font defaults to weight 200; select real axes instead of synthesizing bold.
    val font=remember { FontFamily(listOf(400,500,600,700,800).map { weight ->
        androidx.compose.ui.text.font.Font(R.font.manrope,weight=FontWeight(weight),
            variationSettings=FontVariation.Settings(FontVariation.weight(weight)))
    }) }
    val configuration=LocalConfiguration.current
    val scale=if(configuration.smallestScreenWidthDp>=840) 2.25f else 1f
    fun TextStyle.interfaceStyle(weight: FontWeight=FontWeight.Medium) = copy(
        fontFamily=font,fontSize=fontSize*scale,lineHeight=lineHeight*scale,fontWeight=weight)
    val typography=Typography().let { base -> base.copy(
        bodyLarge=base.bodyLarge.interfaceStyle(),bodyMedium=base.bodyMedium.interfaceStyle(),
        bodySmall=base.bodySmall.interfaceStyle(),titleLarge=base.titleLarge.interfaceStyle(FontWeight.Bold),
        titleMedium=base.titleMedium.interfaceStyle(FontWeight.SemiBold),titleSmall=base.titleSmall.interfaceStyle(FontWeight.SemiBold),
        labelLarge=base.labelLarge.interfaceStyle(FontWeight.SemiBold),labelMedium=base.labelMedium.interfaceStyle(FontWeight.SemiBold),
        labelSmall=base.labelSmall.interfaceStyle(),headlineLarge=base.headlineLarge.interfaceStyle(FontWeight.Bold),
        headlineMedium=base.headlineMedium.interfaceStyle(FontWeight.Bold),headlineSmall=base.headlineSmall.interfaceStyle(FontWeight.Bold)) }
    MaterialTheme(colorScheme=lightColorScheme(primary=Accent,onPrimary=Paper,background=Background,surface=Paper,onSurface=Ink,onBackground=Ink,outline=Line,secondaryContainer=Wash),typography=typography) {
        CompositionLocalProvider(LocalUiScale provides scale, LocalLayoutDirection provides if(m.language=="ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
            LaunchedEffect(m.message){if(m.message.isNotBlank()){val message=m.message;m.message="";snack.showSnackbar(message)}}
            BackHandler(enabled=m.popup!=null || settings || m.tab!=0) { when { m.popup!=null->m.cancelTranslation(true);settings->settings=false;else->m.tab=0 } }
            Scaffold(containerColor=Background,snackbarHost={SnackbarHost(snack)},bottomBar={
                if(m.panels || m.tab!=1) Surface(color=Paper) {
                    Row(Modifier.fillMaxWidth().height(if(scale>1f)126.dp else 68.dp).drawBehind { drawRect(Accent,size=Size(size.width,3.dp.toPx())) },horizontalArrangement=Arrangement.SpaceEvenly) {
                        val labels=listOf("Книги","Чтение","Закладки","Перевод")
                        val icons=listOf(ReaderIcons.LibraryBooks,ReaderIcons.MenuBook,ReaderIcons.Bookmarks,ReaderIcons.Translate)
                        labels.forEachIndexed { index,label -> Box(Modifier.weight(1f).fillMaxHeight().feedbackClickable { m.tab=index }.padding(top=3.dp)) {
                            // Center the icon in the area below the divider; reserve a separate label baseline.
                            Icon(icons[index],m.tr(label),Modifier.align(Alignment.Center).size((22*scale).dp),tint=if(m.tab==index) Accent else Muted)
                            Text(m.tr(label),Modifier.align(Alignment.BottomCenter).padding(bottom=if(scale>1f)8.dp else 4.dp),
                                fontSize=11.uiSp,lineHeight=13.uiSp,color=if(m.tab==index) Accent else Muted)
                        } }
                    }
                }
            }) { padding -> Box(Modifier.fillMaxSize().padding(padding)) {
                // Keep the navigator mounted under the other tabs, avoiding reparsing the book.
                if(m.session!=null) key(m.session!!) { ReaderScreen(m,activity) { settings=true } }
                if(m.tab!=1) Surface(Modifier.fillMaxSize(),color=Background) {
                    when(m.tab){0->LibraryScreen(m,{settings=true});2->SavedScreen(m,false,{settings=true});3->SavedScreen(m,true,{settings=true})}
                }
                if(m.tab==1 && m.session==null) Empty(m.tr("Добавьте книгу или выберите книгу на полке"))
                if(m.busy) Box(Modifier.fillMaxSize().background(Background.copy(alpha=.9f)).clickable(enabled=true,onClick={}),contentAlignment=Alignment.Center){Text(m.tr("Подождите…"),color=Accent)}
                if(m.popup!=null) TranslationOverlay(m)
            } }
            if(settings) AppSettings(m){settings=false}
        }
    }
}

// Use one visible outline for all modal windows, including on E Ink displays.
@Composable private fun readerDialogModifier(): Modifier = Modifier
    .width(if(LocalUiScale.current>1f)840.dp else 560.dp)
    .border(BorderStroke(2.dp,Accent),AlertDialogDefaults.shape)

@Composable private fun Empty(text: String) { Box(Modifier.fillMaxSize().padding(32.dp),contentAlignment=Alignment.Center){Text(text,color=Muted)} }
@Composable private fun Action(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean=true, size: Dp?=null, click: ()->Unit) {
    val scale=LocalUiScale.current
    ReaderIconButton(onClick=click,enabled=enabled,modifier=Modifier.size(size ?: if(scale>1f)84.dp else 48.dp)){
        Icon(icon,label,Modifier.size((24*scale).dp))
    }
}
@Composable private fun SectionHeader(m: AppModel, title: String, settings: ()->Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically){
        Text(m.tr(title),Modifier.weight(1f),style=MaterialTheme.typography.headlineLarge)
        Action(ReaderIcons.Settings,m.tr("Настройки приложения"),click=settings)
    }
}

@Composable private fun LibraryScreen(m: AppModel, settings: ()->Unit) {
    var group by remember { mutableStateOf("all") }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(0) }
    var createGroup by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Book?>(null) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){ if(it.isNotEmpty())m.import(it) }
    val coverPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){ uri -> val book=edit;if(uri!=null&&book!=null)m.setCover(book,uri) }
    Column(Modifier.fillMaxSize().padding(horizontal=24.dp)) {
        Row(Modifier.fillMaxWidth().padding(top=24.dp,bottom=22.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("Readamour",Modifier.weight(1f),fontSize=28.uiSp,fontWeight=FontWeight.ExtraBold)
            Action(ReaderIcons.Settings,m.tr("Настройки приложения"),click=settings)
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)){Text(m.tr("Ваша личная библиотека"),color=Accent,fontSize=11.uiSp);Text(m.tr("Мои книги"),style=MaterialTheme.typography.headlineLarge)}
            ReaderButton(kind=ReaderButtonKind.Outlined,onClick={picker.launch(arrayOf("application/epub+zip","application/octet-stream"))},shape=RoundedCornerShape(11.dp)){Text(m.tr("Добавить книгу"))}
        }
        val ongoing=m.books.filter{it.lastOpened>0}
        if(ongoing.isNotEmpty()) OutlinedCard(Modifier.fillMaxWidth().padding(top=16.dp).feedbackClickable { group="reading" },shape=RoundedCornerShape(11.dp),colors=CardDefaults.outlinedCardColors(containerColor=Paper),border=BorderStroke(1.dp,Accent)) {
            Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically){
                Icon(ReaderIcons.AutoStories,null,Modifier.size((34*LocalUiScale.current).dp),tint=Accent)
                Column(Modifier.weight(1f).padding(horizontal=14.dp)){Text(m.tr("Сейчас читаю"),fontWeight=FontWeight.SemiBold);Text(ongoing.first().title,maxLines=1,overflow=TextOverflow.Ellipsis,color=Muted,fontSize=12.uiSp)}
                ReaderButton(onClick={m.open(ongoing.first())},shape=RoundedCornerShape(10.dp)){Text(m.tr("Открыть книгу"))}
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(top=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            ReaderFilterChip(group=="all",{group="all"},label={Text(m.tr("Все"))})
            ReaderFilterChip(group=="favorites",{group="favorites"},label={Text(m.tr("Избранное"))})
            m.groups.forEach { g -> ReaderFilterChip(group==g,{group=g},label={Text(g)}) }
            ReaderButton(kind=ReaderButtonKind.Text,onClick={createGroup=true}){Text(m.tr("+ Создать группу"))}
        }
        OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(vertical=8.dp),singleLine=true,label={Text(m.tr("Поиск книг"))},leadingIcon={Icon(ReaderIcons.Search,null,Modifier.size((24*LocalUiScale.current).dp))})
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically){
            Text(m.tr("Сортировка"),color=Muted,fontSize=12.uiSp)
            Choice(listOf("Последнее открытие","Название","Автор").map{m.tr(it)},sort,{sort=it})
        }
        var filtered=m.books.filter { b -> (group=="all" || group=="favorites"&&b.favorite || group=="reading"&&b.lastOpened>0 || b.group==group) && (query.isBlank() || b.title.contains(query,true)||b.author.contains(query,true)) }
        filtered=when(sort){1->filtered.sortedBy{it.title.lowercase()};2->filtered.sortedBy{it.author.lowercase()};else->filtered.sortedByDescending{it.lastOpened}}
        if(filtered.isEmpty()) Empty(m.tr(if(m.books.isEmpty()) "Здесь пока нет книг" else "Совпадений нет"))
        else {
            val textDirection=LocalLayoutDirection.current
            val largeTablet=LocalUiScale.current>1f
            // Shelf order stays left to right; book text keeps its language direction.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                LazyVerticalGrid(GridCells.Fixed(if(largeTablet)3 else 2),Modifier.weight(1f),
                    horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp),
                    contentPadding=PaddingValues(bottom=16.dp)) {
                    gridItems(filtered,key={it.id}) { b ->
                        CompositionLocalProvider(LocalLayoutDirection provides textDirection) {
                            BookCard(m,b,{m.open(b)},{edit=b})
                        }
                    }
                }
            }
        }
    }
    if(createGroup) InputDialog(m,"+ Создать группу","Название",""){name->createGroup=false;if(name!=null)m.addGroup(name)}
    if(edit!=null) {
        val book=m.books.find{it.id==edit!!.id} ?: edit!!
        EditBook(m,book,{edit=null},{coverPicker.launch(arrayOf("image/*"))})
    }
}

@Composable private fun BookCard(m: AppModel,b: Book,open: ()->Unit,edit: ()->Unit) {
    // The card is a compact shelf item, independent of the large application controls.
    val cardScale=if(LocalUiScale.current>1f)LocalUiScale.current/2f else LocalUiScale.current
    CompositionLocalProvider(LocalUiScale provides cardScale) {
    ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(fontSize=(16*cardScale).sp,lineHeight=(24*cardScale).sp)) {
    OutlinedCard(Modifier.fillMaxWidth().feedbackClickable(shape=RoundedCornerShape(11.dp),onClick=open),shape=RoundedCornerShape(11.dp),border=BorderStroke(1.dp,Line),colors=CardDefaults.outlinedCardColors(containerColor=Paper)){
        Column(Modifier.padding(7.dp)){
            var bitmap by remember(b.cover) { mutableStateOf<android.graphics.Bitmap?>(null) }
            LaunchedEffect(b.cover){bitmap=withContext(Dispatchers.IO){m.library.coverFile(b)?.let{BitmapFactory.decodeFile(it.path)}}}
            val color=listOf(Color(0xff738fa1),Color(0xffb67752),Color(0xff627c68),Color(0xffb49b4c))[b.id.first().code%4]
            Box(Modifier.fillMaxWidth(.68f).align(Alignment.CenterHorizontally).aspectRatio(750f/1030f).clip(RoundedCornerShape(8.dp)).background(color)) {
                if(bitmap!=null) Image(bitmap!!.asImageBitmap(),b.title,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                else Column(Modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.SpaceBetween){
                    Text(b.author.uppercase(),color=Color.White,fontSize=9.uiSp,maxLines=2)
                    Text(b.title,color=Color.White,fontFamily=FontFamily.Serif,fontSize=21.uiSp,maxLines=5,overflow=TextOverflow.Ellipsis)
                    Text("────  ▪ ▪ ▪  ────",color=Color.White,fontSize=10.uiSp)
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f).padding(top=5.dp)){
                Text(b.title,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(b.author,color=Muted,fontSize=12.uiSp,maxLines=1,overflow=TextOverflow.Ellipsis)
            };Action(ReaderIcons.MoreHoriz,m.tr("Настройки книги"),size=48.dp,click=edit)}
            val latest=if(m.session?.bookId==b.id)m.currentLocator else parseLocator(b.locator)
            val progress=latest?.locations?.totalProgression?.toFloat() ?: 0f
            LinearProgressIndicator(progress={progress},Modifier.fillMaxWidth().padding(top=8.dp).height(3.dp),color=Accent,trackColor=Line)
        }
    }
}
    }
    }

@Composable private fun EditBook(m: AppModel,b: Book,close: ()->Unit,cover: ()->Unit) {
    var title by remember(b.id){mutableStateOf(b.title)};var author by remember(b.id){mutableStateOf(b.author)}
    var group by remember(b.id){mutableStateOf(b.group)}
    AlertDialog(properties=DialogProperties(usePlatformDefaultWidth=LocalUiScale.current==1f),modifier=readerDialogModifier(),onDismissRequest=close,title={Text(m.tr("Настройки книги"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
        OutlinedTextField(title,{title=it},label={Text(m.tr("Название"))});OutlinedTextField(author,{author=it},label={Text(m.tr("Автор"))})
        val options=listOf(m.tr("Без группы"))+m.groups
        Choice(options,(m.groups.indexOf(group)+1).coerceAtLeast(0),{group=if(it==0)"" else m.groups[it-1]})
        ReaderButton(kind=ReaderButtonKind.Text,onClick={m.updateBook(b.copy(favorite=!b.favorite))}){Text(m.tr(if(b.favorite)"Убрать из избранного" else "В избранное"))}
        ReaderButton(kind=ReaderButtonKind.Text,onClick=cover){Text(m.tr("Загрузить изображение"))}
        Text("750 × 1030 / 1500 × 2060",color=Muted,fontSize=12.uiSp)
        ReaderButton(kind=ReaderButtonKind.Text,onClick={m.setCover(b,null)}){Text(m.tr("Исходная обложка"))}
    }},confirmButton={ReaderButton(kind=ReaderButtonKind.Text,onClick={m.updateBook(b.copy(title=title.ifBlank{b.title},author=author,group=group));close()}){Text(m.tr("Сохранить изменения"))}},dismissButton={ReaderButton(kind=ReaderButtonKind.Text,onClick=close){Text(m.tr("Отменить"))}})
}

@Composable private fun Choice(options: List<String>, selected: Int, change: (Int)->Unit) {
    var expanded by remember{mutableStateOf(false)}
    Box { ReaderButton(kind=ReaderButtonKind.Text,onClick={expanded=true}){Text(options.getOrElse(selected){options.firstOrNull().orEmpty()})}
        DropdownMenu(expanded,{expanded=false},modifier=Modifier.border(BorderStroke(2.dp,Accent),MaterialTheme.shapes.extraSmall)){options.forEachIndexed{i,s->ReaderMenuItem(text={Text(s)},onClick={expanded=false;change(i)})}}
    }
}

@Composable private fun ReaderScreen(m: AppModel,activity: MainActivity,settings: ()->Unit) {
    val session=m.session ?: return
    val density=LocalDensity.current
    var appearance by remember { mutableStateOf(false) };var toc by remember { mutableStateOf(false) }
    var bookmarkList by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) };var slider by remember{mutableStateOf(false)}
    val location=m.currentLocator
    val pos=location?.locations?.position ?: 1
    val count=session.positions.size.coerceAtLeast(1)
    Column(Modifier.fillMaxSize().background(Paper)) {
        if(LocalUiScale.current==1f || !m.panels) Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
            Text("Readamour",color=Muted,fontSize=11.uiSp)
            Text((location?.title ?: m.currentBook?.title.orEmpty())+" · ${m.chapterPage} / ${m.chapterPages}",Modifier.weight(1f).padding(horizontal=12.dp).feedbackClickable {toc=true},maxLines=1,overflow=TextOverflow.Ellipsis,color=Muted,fontSize=11.uiSp)
            Text("≈ $pos / $count",Modifier.feedbackClickable {slider=!slider},color=Accent,fontSize=11.uiSp)
        }
        if(m.panels) Column(Modifier.fillMaxWidth().padding(horizontal=16.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                if(LocalUiScale.current>1f) Column(Modifier.weight(1f).padding(end=8.dp)) {
                    Text(m.currentBook?.title.orEmpty(),maxLines=1,overflow=TextOverflow.Ellipsis,
                        fontSize=16.uiSp,lineHeight=20.uiSp,fontWeight=FontWeight.SemiBold)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Readamour · "+(location?.title ?: "")+" · ${m.chapterPage} / ${m.chapterPages}",
                            Modifier.weight(1f).feedbackClickable {toc=true},maxLines=1,overflow=TextOverflow.Ellipsis,
                            color=Muted,fontSize=11.uiSp,lineHeight=14.uiSp)
                        Text("≈ $pos / $count",Modifier.padding(start=12.dp).feedbackClickable {slider=!slider},
                            color=Accent,fontSize=11.uiSp,lineHeight=14.uiSp)
                    }
                } else Text(m.currentBook?.title.orEmpty(),Modifier.weight(1f).background(Wash,RoundedCornerShape(8.dp)).padding(8.dp),maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold)
                Action(ReaderIcons.Search,m.tr("Поиск в книге"),click={searching=true})
                Action(ReaderIcons.FormatSize,m.tr("Оформление чтения"),click={appearance=true})
                Action(ReaderIcons.Settings,m.tr("Настройки приложения"),click=settings)
                Action(ReaderIcons.List,m.tr("Оглавление"),click={toc=true})
                Action(ReaderIcons.Bookmarks,m.tr("Мои закладки"),enabled=!m.isDensity,click={bookmarkList=true})
            }
            Row(Modifier.fillMaxWidth().heightIn(min=if(LocalUiScale.current>1f)80.dp else 0.dp).padding(bottom=if(LocalUiScale.current>1f)0.dp else 6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Text(m.selection?.text ?: m.tr("Выделите текст"),Modifier.weight(1f).background(Wash,RoundedCornerShape(6.dp)).padding(7.dp),maxLines=1,overflow=TextOverflow.Ellipsis,color=Muted,fontSize=13.uiSp)
                if(m.isDensity) ReaderButton(kind=ReaderButtonKind.Text,onClick={m.returnFromDensity()}){Text(m.tr("Вернуться к книге"))}
                ReaderButton(kind=ReaderButtonKind.Tonal,modifier=Modifier.heightIn(min=if(LocalUiScale.current>1f)72.dp else 40.dp),onClick={m.translateSelection()},enabled=m.selection!=null&&!m.isDensity,colors=ButtonDefaults.filledTonalButtonColors(containerColor=if(m.popup!=null)Accent else Wash,contentColor=if(m.popup!=null)Paper else Ink),shape=RoundedCornerShape(6.dp),contentPadding=PaddingValues(horizontal=12.dp,vertical=4.dp)){Text(m.tr("Перевести"),fontSize=12.uiSp)}
                ReaderButton(kind=ReaderButtonKind.Tonal,modifier=Modifier.heightIn(min=if(LocalUiScale.current>1f)72.dp else 40.dp),onClick={m.bookmarkSelection()},enabled=m.selection!=null&&!m.isDensity,shape=RoundedCornerShape(6.dp),contentPadding=PaddingValues(horizontal=12.dp,vertical=4.dp)){Text(m.tr("Закладка"),fontSize=12.uiSp)}
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned{m.readerTopDp=it.positionInRoot().y/density.density}){
            AndroidView(factory={ context -> FragmentContainerView(context).apply {
                id=R.id.reader_container
                activity.supportFragmentManager.beginTransaction().add(this,session.fragment,"reader-${session.bookId}").commitNow()
                session.mounted=true
                val navigation=org.readium.r2.navigator.util.DirectionalNavigationAdapter(session.fragment)
                session.fragment.addInputListener(object: org.readium.r2.navigator.input.InputListener by navigation {
                    override fun onKey(event: org.readium.r2.navigator.input.KeyEvent)=if(session.ready)navigation.onKey(event)else true
                })
            } },modifier=Modifier.fillMaxSize(),onRelease={
                if(session.fragment.isAdded) activity.supportFragmentManager.beginTransaction().remove(session.fragment).commitNowAllowingStateLoss()
                session.release()
            })
            LaunchedEffect(session) {
                session.fragment.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while(m.session===session && !session.ready)delay(25)
                    if(m.session===session){m.decorate(session);m.applyExtraStyles(session)}
                    awaitCancellation()
                }
            }
        }
        if(slider) Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically){
            Action(ReaderIcons.ChevronLeft,m.tr("Предыдущая страница")){session.fragment.goBackward(false)}
            Slider(pos.toFloat(),{v->session.positions.getOrNull(v.toInt()-1)?.let{session.fragment.go(it,false)}},Modifier.weight(1f),valueRange=1f..count.coerceAtLeast(2).toFloat())
            Action(ReaderIcons.ChevronRight,m.tr("Следующая страница")){session.fragment.goForward(false)}
        }
    }
    if(appearance) ReadingOptions(m){appearance=false}
    if(toc) TocDialog(m){toc=false}
    if(bookmarkList) BookBookmarks(m){bookmarkList=false}
    if(searching) SearchDialog(m){searching=false;m.stopSearch()}
}

@Composable private fun SavedScreen(m: AppModel,word: Boolean,settings: ()->Unit) {
    var query by remember { mutableStateOf("") }
    val source=if(word)m.words else m.bookmarks
    Column(Modifier.fillMaxSize()){
        SectionHeader(m,if(word)"Перевод" else "Мои закладки",settings)
        OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(horizontal=24.dp),singleLine=true,label={Text(m.tr(if(word)"Поиск в переводах" else "Поиск в закладках"))},leadingIcon={Icon(ReaderIcons.Search,null,Modifier.size((24*LocalUiScale.current).dp))})
        if(word && source.any{it.translation.isBlank()}) ReaderButton(kind=ReaderButtonKind.Text,onClick={m.translateMissing()},modifier=Modifier.padding(horizontal=18.dp)){Text(m.tr("Перевести без перевода"))}
        val filtered=source.filter{query.isBlank()||it.text.contains(query,true)||it.translation.contains(query,true)}
        if(filtered.isEmpty()) Empty(m.tr(if(source.isEmpty())if(word)"Новые слова останутся здесь" else "Сохраните первую цитату" else "Совпадений нет"))
        else LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            items(filtered,key={it.id}){item-> val book=m.books.find{it.id==item.bookId}
                OutlinedCard(shape=RoundedCornerShape(11.dp),colors=CardDefaults.outlinedCardColors(containerColor=Paper),border=BorderStroke(1.dp,Line)){
                    Column(Modifier.fillMaxWidth().padding(16.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically){Text(item.text,Modifier.weight(1f),fontSize=18.uiSp,fontWeight=if(word)FontWeight.SemiBold else FontWeight(((book?.settings?.weight ?: 1f)*400).toInt().coerceIn(100,900)),fontFamily=bookFont(book?.settings?.font ?: "Literata"))
                            Action(ReaderIcons.DeleteOutline,m.tr("Удалить")){m.delete(item,word)}}
                        Text(book?.title.orEmpty(),color=Muted,fontSize=12.uiSp,maxLines=1,overflow=TextOverflow.Ellipsis)
                        if(word){Text(m.tr(if(item.translation.isBlank())"Без перевода" else "Переведено"),color=Accent,fontSize=11.uiSp)
                            if(item.translation.isNotBlank())Text(item.translation,Modifier.padding(top=6.dp))}
                        Row{ReaderButton(kind=ReaderButtonKind.Text,onClick={m.go(item)}){Text(m.tr("К тексту →"))}
                            if(word) ReaderButton(kind=ReaderButtonKind.Text,onClick={m.startTranslation(item.copy(language=m.translationLanguage),true)}){Text(m.tr("Перевести"))}}
                    }
                }
            }
        }
    }
}

@Composable private fun TranslationOverlay(m: AppModel) {
    val p=m.popup ?: return
    val density=LocalDensity.current
    var cardHeight by remember(p.item.id){mutableStateOf(260f)}
    // Overlay changes do not resize the navigator or change EPUB pagination.
    BoxWithConstraints(Modifier.fillMaxSize()){
        val width=(maxWidth-44.dp).coerceAtLeast(1.dp).coerceAtMost(if(LocalUiScale.current>1f)1050.dp else 520.dp)
        val right=(maxWidth-width-22.dp).value.coerceAtLeast(0f)
        val x=if(p.anchor==null)right else (p.anchor.centerX()-width.value/2).coerceIn(0f,right)
        val maximumY=(maxHeight.value-cardHeight-12).coerceAtLeast(12f)
        val y=if(p.anchor==null)110f.coerceAtMost(maximumY) else {
            val top=m.readerTopDp+p.anchor.top
            val bottom=m.readerTopDp+p.anchor.bottom
            (if(top>=cardHeight+12)top-cardHeight-8 else bottom+8).coerceIn(12f,maximumY)
        }
        OutlinedCard(Modifier.absoluteOffset(x.dp,y.dp).width(width).onGloballyPositioned{cardHeight=it.size.height/density.density},shape=RoundedCornerShape(12.dp),border=BorderStroke(2.dp,Accent),colors=CardDefaults.outlinedCardColors(containerColor=Paper)){
            Column(Modifier.padding(27.dp).heightIn(max=if(LocalUiScale.current>1f)720.dp else 480.dp).verticalScroll(rememberScrollState())){
                Row(verticalAlignment=Alignment.CenterVertically){Text(p.item.text,Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=18.uiSp);Action(ReaderIcons.Close,m.tr("Закрыть перевод")){m.cancelTranslation(true)}}
                if(p.loading){Text(m.tr("Перевожу…"),Modifier.padding(vertical=12.dp));ReaderButton(kind=ReaderButtonKind.Text,onClick={m.cancelTranslation()}){Text(m.tr("Отменить запрос"))}}
                else if(p.error.isNotBlank()){Text(p.error,color=Muted);ReaderButton(kind=ReaderButtonKind.Text,onClick={m.startTranslation(p.item,anchor=p.anchor)}){Text(m.tr("Повторить"))}}
                else Text(p.result,Modifier.padding(vertical=10.dp))
                ReaderButton(onClick={m.savePopup()},shape=RoundedCornerShape(8.dp)){Text(m.tr("Сохранить слово"))}
            }
        }
    }
}

@Composable private fun InputDialog(m: AppModel,title: String,label: String,initial: String,result: (String?)->Unit) {
    var text by remember{mutableStateOf(initial)}
    AlertDialog(properties=DialogProperties(usePlatformDefaultWidth=LocalUiScale.current==1f),modifier=readerDialogModifier(),onDismissRequest={result(null)},title={Text(m.tr(title))},text={OutlinedTextField(text,{text=it},label={Text(m.tr(label))},singleLine=true)},confirmButton={ReaderButton(kind=ReaderButtonKind.Text,onClick={result(text)}){Text(m.tr("Готово"))}},dismissButton={ReaderButton(kind=ReaderButtonKind.Text,onClick={result(null)}){Text(m.tr("Отменить"))}})
}

@Composable private fun TocDialog(m: AppModel,close: ()->Unit) {
    val session=m.session ?: return
    fun flatten(links: List<Link>, depth: Int=0): List<Pair<Link,Int>> = links.flatMap{listOf(it to depth)+flatten(it.children,depth+1)}
    val toc=flatten(session.publication.tableOfContents)
    AlertDialog(properties=DialogProperties(usePlatformDefaultWidth=LocalUiScale.current==1f),modifier=readerDialogModifier(),onDismissRequest=close,title={Text(m.tr("Оглавление"))},text={if(toc.isEmpty())Text(m.tr("В книге нет оглавления"))else LazyColumn{items(toc){(link,depth)->Text(link.title ?: link.href.toString(),Modifier.fillMaxWidth().feedbackClickable {session.fragment.go(link,false);close()}.padding(start=(depth*12).dp,top=12.dp,bottom=12.dp))}}},confirmButton={ReaderButton(kind=ReaderButtonKind.Text,onClick=close){Text(m.tr("Готово"))}})
}

@Composable private fun BookBookmarks(m: AppModel,close: ()->Unit) {
    val saved=m.bookmarks.filter{it.bookId==m.session?.bookId}
    AlertDialog(properties=DialogProperties(usePlatformDefaultWidth=LocalUiScale.current==1f),modifier=readerDialogModifier(),onDismissRequest=close,title={Text(m.tr("Мои закладки"))},text={
        if(saved.isEmpty())Text(m.tr("Сохраните первую цитату"))
        else LazyColumn(Modifier.heightIn(max=600.dp)){items(saved,key={it.id}){item->
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(item.text,Modifier.weight(1f).feedbackClickable {m.go(item);close()}.padding(vertical=12.dp),fontFamily=bookFont(m.currentBook?.settings?.font ?: "Literata"))
                Action(ReaderIcons.DeleteOutline,m.tr("Удалить")){m.delete(item,false)}
            }
        }}
    },confirmButton={ReaderButton(kind=ReaderButtonKind.Text,onClick=close){Text(m.tr("Готово"))}})
}

@Composable private fun SearchDialog(m: AppModel,close: ()->Unit) {
    var query by remember{mutableStateOf("")}
    LaunchedEffect(query){delay(350);m.search(query)}
    AlertDialog(properties=DialogProperties(usePlatformDefaultWidth=LocalUiScale.current==1f),modifier=readerDialogModifier(),onDismissRequest=close,title={Text(m.tr("Поиск в книге"))},text={Column{
        OutlinedTextField(query,{query=it},singleLine=true,label={Text(m.tr("Найти"))})
        if(m.searching)Text(m.tr("Подождите…"),color=Muted)
        LazyColumn(Modifier.heightIn(max=450.dp)){items(m.searchResults){location->Text(location.text.highlight ?: location.title.orEmpty(),Modifier.fillMaxWidth().feedbackClickable {m.session?.fragment?.go(location,false);close()}.padding(vertical=12.dp))}}
    }},confirmButton={ReaderButton(kind=ReaderButtonKind.Text,onClick=close){Text(m.tr("Готово"))}})
}

@Composable private fun ReadingOptions(m: AppModel,close: ()->Unit) {
    val book=m.currentBook ?: return
    var s by remember(book.id){mutableStateOf(book.settings)}
    fun change(value: ReadingSettings){s=value;m.updateBook(book.copy(settings=value,locator=m.currentLocator?.toJSON()?.toString() ?: book.locator))}
    AlertDialog(properties=DialogProperties(usePlatformDefaultWidth=LocalUiScale.current==1f),modifier=readerDialogModifier(),onDismissRequest=close,title={Text(m.tr("Оформление чтения"))},text={Column(Modifier.heightIn(max=if(LocalUiScale.current>1f)975.dp else 650.dp).verticalScroll(rememberScrollState())){
        Row{ReaderButton(kind=ReaderButtonKind.Text,onClick={change(ReadingSettings())}){Text(m.tr("Обычный"))};ReaderButton(kind=ReaderButtonKind.Text,onClick={change(s.copy(size=1.5f,line=if(s.publisherStyles)s.line else 1.7f))}){Text(m.tr("Крупный"))};ReaderButton(kind=ReaderButtonKind.Text,onClick={change(s.copy(size=.8f,line=1.3f,paragraph=.1f,margin=.5f,compactHeading=true,publisherStyles=false))}){Text(m.tr("Плотный"))}}
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(m.tr("Оригинальное оформление"),Modifier.weight(1f))
            Switch(s.publisherStyles,{change(s.copy(publisherStyles=it))})
        }
        if(s.publisherStyles) Text(m.tr("Чтобы выбрать свой шрифт и интервалы, отключите эту настройку."),color=Muted,fontSize=11.uiSp)
        SettingSlider(m,"Размер шрифта",s.size,.65f..2.2f){change(s.copy(size=it))}
        SettingSlider(m,"Боковые поля",s.margin,.2f..3f){change(s.copy(margin=it))}
        if(!s.publisherStyles){
            val fonts=listOf("Literata","Georgia","Times New Roman","Playfair Display","Manrope","Nunito Sans","Arial","Verdana")
            Text(m.tr("Шрифт книги"));Choice(fonts,fonts.indexOf(s.font).coerceAtLeast(0),{change(s.copy(font=fonts[it]))})
            Text(m.tr("Аналоги: Georgia — Gelasio; Times New Roman — Tinos; Arial — Arimo; Verdana — Open Sans"),fontSize=11.uiSp,color=Muted)
            SettingSlider(m,"Насыщенность",s.weight,.75f..1.75f){change(s.copy(weight=it))}
            SettingSlider(m,"Межстрочный интервал",s.line,1f..2.4f){change(s.copy(line=it))}
            SettingSlider(m,"Между абзацами",s.paragraph,0f..2f){change(s.copy(paragraph=it))}
            SettingSlider(m,"Красная строка",s.indent,0f..3f){change(s.copy(indent=it))}
            SettingSlider(m,"Между буквами",s.letters,0f..0.3f){change(s.copy(letters=it))}
            SettingSlider(m,"Между словами",s.words,0f..1f){change(s.copy(words=it))}
            SettingSlider(m,"Поле сверху",s.top,0f..60f){change(s.copy(top=it))}
            SettingSlider(m,"Поле снизу",s.bottom,0f..60f){change(s.copy(bottom=it))}
            Row(verticalAlignment=Alignment.CenterVertically){Text(m.tr("По ширине"),Modifier.weight(1f));Switch(s.justify,{change(s.copy(justify=it))})}
            Row(verticalAlignment=Alignment.CenterVertically){Text(m.tr("Компактный"),Modifier.weight(1f));Switch(s.compactHeading,{change(s.copy(compactHeading=it))})}
        }
        Text(m.tr("Режим чтения"));Choice(listOf(m.tr("По страницам"),m.tr("Прокрутка")),if(s.scroll)1 else 0,{change(s.copy(scroll=it==1))})
        ReaderButton(kind=ReaderButtonKind.Text,onClick={close();if(m.isDensity)m.returnFromDensity() else m.density()}){Text(m.tr(if(m.isDensity)"Вернуться к книге" else "Открыть образец плотности"))}
    }},confirmButton={ReaderButton(kind=ReaderButtonKind.Text,onClick=close){Text(m.tr("Готово"))}})
}

@Composable private fun SettingSlider(m: AppModel,title: String,value: Float,range: ClosedFloatingPointRange<Float>,change: (Float)->Unit) {
    var pending by remember(value){mutableStateOf(value)}
    LaunchedEffect(pending){delay(250);if(pending!=value)change(pending)}
    var editing by remember{mutableStateOf(false)}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(m.tr(title),Modifier.weight(1f));ReaderButton(kind=ReaderButtonKind.Text,onClick={editing=true}){Text("%.2f".format(pending),fontSize=12.uiSp)}}
    Slider(pending,{pending=it},onValueChangeFinished={change(pending)},valueRange=range)
    if(editing) InputDialog(m,title,title,"%.2f".format(java.util.Locale.ROOT,pending)){raw->editing=false;raw?.replace(',','.')?.toFloatOrNull()?.takeIf{it.isFinite()}?.coerceIn(range.start,range.endInclusive)?.let{pending=it;change(it)}}
}

@Composable private fun AppSettings(m: AppModel,close: ()->Unit) {
    var locale by remember{mutableStateOf(m.locale)};var target by remember{mutableStateOf(m.targetLanguage)}
    var credential by remember{mutableStateOf("")};var remove by remember{mutableStateOf(false)}
    AlertDialog(properties=DialogProperties(usePlatformDefaultWidth=LocalUiScale.current==1f),modifier=readerDialogModifier(),onDismissRequest=close,title={Text(m.tr("Настройки приложения"))},text={Column(Modifier.heightIn(max=if(LocalUiScale.current>1f)975.dp else 650.dp).verticalScroll(rememberScrollState())){
        Text(m.tr("Язык приложения"));val appLanguages=listOf("device" to m.tr("Как на устройстве"))+UiText.languages
        Choice(appLanguages.map{it.second},appLanguages.indexOfFirst{it.first==locale}.coerceAtLeast(0),{locale=appLanguages[it].first})
        val effectiveTarget=target.ifEmpty{locale.takeUnless{it=="device"} ?: m.language}
        Text(m.tr("Язык перевода"));Choice(UiText.languages.map{it.second},UiText.languages.indexOfFirst{it.first==effectiveTarget}.coerceAtLeast(0),{target=UiText.languages[it].first})
        HorizontalDivider(Modifier.padding(vertical=12.dp))
        if(BuildConfig.PERSONAL_KEY){
            Text("OpenAI",fontWeight=FontWeight.Bold)
            Text(m.tr("Запросы оплачиваются с вашего аккаунта OpenAI"),fontSize=12.uiSp,color=Muted)
            OutlinedTextField(credential,{credential=it;remove=false},label={Text(m.tr("Ключ OpenAI"))},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
            if(m.hasCredential&&!remove) {Text(m.tr("Ключ сохранён"),color=Accent);ReaderButton(kind=ReaderButtonKind.Text,onClick={remove=true;credential=""}){Text(m.tr("Удалить ключ"))}}
        }
        Text("Readamour ${BuildConfig.VERSION_NAME} · ${if(BuildConfig.PERSONAL_KEY)"Personal" else "Service"}",Modifier.padding(top=16.dp),fontSize=12.uiSp,color=Muted)
    }},confirmButton={ReaderButton(kind=ReaderButtonKind.Text,onClick={m.configure(locale,target,if(remove)"" else credential.takeIf{it.isNotBlank()});close()}){Text(m.tr("Сохранить изменения"))}},dismissButton={ReaderButton(kind=ReaderButtonKind.Text,onClick=close){Text(m.tr("Отменить"))}})
}
