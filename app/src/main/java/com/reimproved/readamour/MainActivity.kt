package com.reimproved.readamour

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity

class MainActivity: FragmentActivity() {
    private val model: AppModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        // Durable locations/settings come from SQLite. Do not resurrect a Readium Fragment
        // with a missing in-memory Publication after Android has reclaimed the process.
        super.onCreate(null)
        if(savedInstanceState!=null) model.recreateReader()
        WindowCompat.setDecorFitsSystemWindows(window,true)
        WindowInsetsControllerCompat(window,window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent { ReadamourApp(model,this) }
        if(savedInstanceState==null) accept(intent)
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); accept(intent) }
    private fun accept(intent: Intent?) {
        val uri=if(intent?.action==Intent.ACTION_SEND) {
            @Suppress("DEPRECATION") intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        } else if(intent?.action==Intent.ACTION_VIEW) intent.data else null
        if(uri!=null && uri.scheme in setOf("content","file")) model.import(listOf(uri))
    }
    override fun onStop() { model.flushPosition(); super.onStop() }
}
