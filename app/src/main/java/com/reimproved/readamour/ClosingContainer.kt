package com.reimproved.readamour

import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.data.ReadError
import org.readium.r2.shared.util.file.FileSystemError
import org.readium.r2.shared.util.resource.Resource

/** A WebView can finish an image request after its reader is removed. Convert that
 * archive-close race into a normal failed resource instead of an uncaught JNI error. */
class ClosingContainer(private val delegate: Container<Resource>): Container<Resource> by delegate {
    private val closed=AtomicBoolean(false)
    override fun get(url: Url): Resource? {
        if(closed.get())return null
        val resource=delegate[url] ?: return null
        return object: Resource by resource {
            override suspend fun read(range: LongRange?): Try<ByteArray,ReadError> {
                if(closed.get())return unavailable()
                return try { resource.read(range) }
                catch(e: IllegalStateException){ unavailable(e) }
            }
        }
    }
    private fun unavailable(cause: Exception?=null): Try<ByteArray,ReadError> =
        Try.failure(ReadError.Access(FileSystemError.IO(IOException("Publication resource is closed",cause))))
    override fun close(){if(closed.compareAndSet(false,true))delegate.close()}
}
