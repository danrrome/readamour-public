package com.reimproved.readamour

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipFile
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.cover
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.asset.ContainerAsset
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toUrl
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ReadingSettings(
    val font: String = "Literata", val size: Float = 1f, val weight: Float = 1f,
    val line: Float = 1.5f, val margin: Float = 1f, val paragraph: Float = .4f,
    val indent: Float = 1f, val letters: Float = 0f, val words: Float = 0f,
    val top: Float = 12f, val bottom: Float = 12f, val justify: Boolean = true,
    val scroll: Boolean = false, val compactHeading: Boolean = false,
    val publisherStyles: Boolean = true
) {
    fun json() = JSONObject().apply {
        put("font", font); put("size", size); put("weight", weight); put("line", line)
        put("margin", margin); put("paragraph", paragraph); put("indent", indent)
        put("letters", letters); put("words", words); put("top", top); put("bottom", bottom)
        put("justify", justify); put("scroll", scroll); put("compactHeading", compactHeading)
        put("publisherStyles", publisherStyles)
    }.toString()
    companion object {
        fun parse(raw: String): ReadingSettings = runCatching {
            val j = JSONObject(raw)
            ReadingSettings(j.optString("font", "Literata"), j.optDouble("size", 1.0).toFloat(),
                j.optDouble("weight", 1.0).toFloat(), j.optDouble("line", 1.5).toFloat(),
                j.optDouble("margin", 1.0).toFloat(), j.optDouble("paragraph", .4).toFloat(),
                j.optDouble("indent", 1.0).toFloat(), j.optDouble("letters", 0.0).toFloat(),
                j.optDouble("words", 0.0).toFloat(), j.optDouble("top", 12.0).toFloat(),
                j.optDouble("bottom", 12.0).toFloat(), j.optBoolean("justify", true),
                j.optBoolean("scroll"), j.optBoolean("compactHeading"), j.optBoolean("publisherStyles", true))
        }.getOrDefault(ReadingSettings())
    }
}

data class Book(val id: String, val file: String, val title: String, val author: String,
    val favorite: Boolean = false, val group: String = "", val lastOpened: Long = 0,
    val locator: String = "", val settings: ReadingSettings = ReadingSettings(), val cover: String = "")
data class SavedText(val id: String, val bookId: String, val text: String, val locator: String,
    val context: String, val translation: String, val language: String, val created: Long)

/** SQLite owns durable state; schema upgrades must migrate, never delete user tables. */
class LibraryDb(context: Context) : SQLiteOpenHelper(context, "readamour.db", null, 1) {
    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE books(id TEXT PRIMARY KEY, file TEXT NOT NULL, title TEXT NOT NULL, author TEXT NOT NULL, favorite INTEGER NOT NULL DEFAULT 0, book_group TEXT NOT NULL DEFAULT '', opened INTEGER NOT NULL DEFAULT 0, locator TEXT NOT NULL DEFAULT '', settings TEXT NOT NULL DEFAULT '{}', cover TEXT NOT NULL DEFAULT '')")
        db.execSQL("CREATE TABLE groups(name TEXT PRIMARY KEY)")
        for (table in listOf("bookmarks", "words")) {
            db.execSQL("CREATE TABLE $table(id TEXT PRIMARY KEY, book_id TEXT NOT NULL REFERENCES books(id), text TEXT NOT NULL, locator TEXT NOT NULL, context TEXT NOT NULL, translation TEXT NOT NULL, language TEXT NOT NULL, created INTEGER NOT NULL, UNIQUE(book_id,locator,language))")
        }
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("No migration exists from $oldVersion to $newVersion; existing data is preserved")
    }
    private fun Cursor.s(name: String) = getString(getColumnIndexOrThrow(name)) ?: ""
    fun books(): List<Book> = readableDatabase.rawQuery("SELECT * FROM books ORDER BY opened DESC, title COLLATE NOCASE", null).use { c ->
        buildList { while (c.moveToNext()) add(Book(c.s("id"), c.s("file"), c.s("title"), c.s("author"),
            c.getInt(c.getColumnIndexOrThrow("favorite")) != 0, c.s("book_group"), c.getLong(c.getColumnIndexOrThrow("opened")),
            c.s("locator"), ReadingSettings.parse(c.s("settings")), c.s("cover"))) }
    }
    fun insert(book: Book) { writableDatabase.insertOrThrow("books", null, ContentValues().apply {
        put("id", book.id); put("file", book.file); put("title", book.title); put("author", book.author); put("cover", book.cover)
    }) }
    fun update(book: Book) { writableDatabase.update("books", ContentValues().apply {
        put("title", book.title); put("author", book.author); put("favorite", if (book.favorite) 1 else 0)
        put("book_group", book.group); put("opened", book.lastOpened); put("locator", book.locator)
        put("settings", book.settings.json()); put("cover", book.cover)
    }, "id=?", arrayOf(book.id)) }
    fun position(id: String, locator: String) { writableDatabase.update("books", ContentValues().apply { put("locator", locator) }, "id=?", arrayOf(id)) }
    fun groups(): List<String> = readableDatabase.rawQuery("SELECT name FROM groups ORDER BY name", null).use { c -> buildList { while(c.moveToNext()) add(c.getString(0)) } }
    fun addGroup(name: String) { if(name.isNotBlank()) writableDatabase.insertWithOnConflict("groups", null, ContentValues().apply { put("name", name.trim()) }, SQLiteDatabase.CONFLICT_IGNORE) }
    fun saved(words: Boolean): List<SavedText> = readableDatabase.rawQuery("SELECT * FROM ${if(words) "words" else "bookmarks"} ORDER BY created DESC", null).use { c ->
        buildList { while(c.moveToNext()) add(SavedText(c.s("id"), c.s("book_id"), c.s("text"), c.s("locator"), c.s("context"), c.s("translation"), c.s("language"), c.getLong(c.getColumnIndexOrThrow("created")))) }
    }
    fun save(item: SavedText, words: Boolean) {
        val table = if(words) "words" else "bookmarks"
        val existing = readableDatabase.rawQuery("SELECT id,translation,locator FROM $table WHERE book_id=?", arrayOf(item.bookId)).use { c ->
            var found: Pair<String,String>?=null
            while(c.moveToNext()) if(anchorKey(c.getString(2))==anchorKey(item.locator)) { found=c.getString(0) to c.getString(1);break }
            found
        }
        if(existing != null) {
            if(item.translation.isNotBlank()) writableDatabase.update(table, ContentValues().apply { put("translation",item.translation);put("language",item.language) }, "id=?", arrayOf(existing.first))
            return
        }
        writableDatabase.insertOrThrow(table, null, ContentValues().apply {
            put("id", item.id); put("book_id",item.bookId); put("text",item.text); put("locator",item.locator)
            put("context",item.context); put("translation",item.translation); put("language",item.language); put("created",item.created)
        })
    }
    fun deleteSaved(id: String, words: Boolean) { writableDatabase.delete(if(words) "words" else "bookmarks", "id=?", arrayOf(id)) }
    fun translated(id: String, result: String, language: String) { writableDatabase.update("words", ContentValues().apply { put("translation",result); put("language",language) }, "id=?", arrayOf(id)) }
}

class EpubLibrary(private val context: Context, private val db: LibraryDb) {
    private val importMutex=Mutex()
    val directory = File(context.filesDir, "Imported Books").apply { mkdirs() }
    private val covers = File(context.filesDir, "covers").apply { mkdirs() }
    private val http = DefaultHttpClient()
    private val assets = AssetRetriever(context.contentResolver, http)
    private val opener = PublicationOpener(DefaultPublicationParser(context, http, assets, pdfFactory = null))
    suspend fun open(book: Book): Publication {
        val source=if(book.id=="readamour-density") File(context.filesDir,"samples/density.epub") else File(directory, book.file)
        val retrieved = assets.retrieve(source.toUrl()).getOrElse { error(it.toString()) }
        val asset=if(retrieved is ContainerAsset)ContainerAsset(retrieved.format,ClosingContainer(retrieved.container))else retrieved
        return opener.open(asset, allowUserInteraction = false).getOrElse { asset.close();error(it.toString()) }
    }
    suspend fun import(uri: Uri): Book = importMutex.withLock { importFile(uri) }
    private suspend fun importFile(uri: Uri): Book {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if(c.moveToFirst()) c.getString(0) else null } ?: "book.epub"
        require(name.endsWith(".epub", true) || context.contentResolver.getType(uri)=="application/epub+zip") { "EPUB_ONLY" }
        val temporary = File(directory, ".import-${UUID.randomUUID()}")
        try {
            context.contentResolver.openInputStream(uri)?.use { input -> temporary.outputStream().use { out ->
                val buffer=ByteArray(64*1024); var total=0L
                while(true) { val n=input.read(buffer); if(n<0) break; total+=n; require(total<=512L*1024*1024) { "BOOK_TOO_LARGE" }; out.write(buffer,0,n) }
            } } ?: error("FILE_UNAVAILABLE")
            ZipFile(temporary).use { zip ->
                require(zip.getEntry("META-INF/container.xml")!=null) { "INVALID_EPUB" }
                require(zip.size()<=100000 && zip.entries().asSequence().sumOf { it.size.coerceAtLeast(0) }<=2L*1024*1024*1024) { "BOOK_TOO_LARGE" }
            }
            val digest=MessageDigest.getInstance("SHA-256")
            temporary.inputStream().use { input -> val buf=ByteArray(65536); while(true){ val n=input.read(buf); if(n<0) break; digest.update(buf,0,n) } }
            val id=digest.digest().joinToString("") { "%02x".format(it) }
            db.books().find { it.id==id }?.let { return it }
            val safe=name.substringBeforeLast('.').replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").take(100).ifBlank { "Book" }
            val file=File(directory, "$safe-${id.take(8)}.epub")
            check(temporary.renameTo(file)) { "IMPORT_FAILED" }
            var book=Book(id,file.name,safe,"")
            try {
                val publication=open(book)
                try {
                    val bitmap=publication.cover()
                    val cover=if(bitmap!=null) File(covers,"$id.jpg").also { f -> f.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,it) } }.name else ""
                    book=book.copy(title=publication.metadata.title ?: safe, author=publication.metadata.authors.joinToString(", ") { it.name ?: "" },cover=cover)
                    db.insert(book)
                } finally { publication.close() }
            } catch(t: Throwable) { file.delete(); throw t }
            return book
        } finally { temporary.delete() }
    }
    fun coverFile(book: Book): File? = book.cover.takeIf { it.isNotBlank() }?.let { File(covers,it) }?.takeIf { it.exists() }
    fun customCover(book: Book, uri: Uri): Book {
        val options=android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds=true }
        context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it,null,options) }
        require(options.outWidth>0 && options.outHeight>0) { "INVALID_IMAGE" }
        options.inJustDecodeBounds=false
        options.inSampleSize=(maxOf(options.outWidth,options.outHeight)/1800).coerceAtLeast(1)
        val bitmap=context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it,null,options) } ?: error("INVALID_IMAGE")
        val target=File(covers,"${book.id}-custom.jpg")
        target.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,it) }
        bitmap.recycle()
        return book.copy(cover=target.name)
    }
}

fun parseLocator(raw: String): Locator? = runCatching { Locator.fromJSON(JSONObject(raw)) }.getOrNull()

/** Synthetic page numbers change with typography; DOM endpoints identify the saved text. */
fun anchorKey(raw: String): String = runCatching {
    val j=JSONObject(raw);val l=j.optJSONObject("locations")
    val exact=l?.optJSONObject("domRange")
    if(exact!=null) j.optString("href")+"#"+exact.toString()
    else j.optString("href")+"#"+j.optJSONObject("text")?.toString().orEmpty()
}.getOrDefault(raw)
