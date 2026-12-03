package com.reimproved.readamour

import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LanguageIntegrationTest {
    @Test fun englishDefaultIgnoresSystemLanguageAndKeepsSavedChoices() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("settings",0)
        val oldLocale=prefs.getString("locale",null)
        val oldTarget=prefs.getString("targetLanguage",null)
        val oldSystem=Locale.getDefault()
        var scenario: ActivityScenario<MainActivity>?=null
        try {
            // A Russian system language must not select Russian on a fresh installation.
            Locale.setDefault(Locale.forLanguageTag("ru"))
            check(prefs.edit().remove("locale").remove("targetLanguage").commit())
            scenario=ActivityScenario.launch(MainActivity::class.java)
            scenario.onActivity { activity ->
                // Android refreshes process locales while launching an Activity.
                // Inject the system-language input at the point where the app reads it.
                Locale.setDefault(Locale.forLanguageTag("ru"))
                val model=ViewModelProvider(activity)[AppModel::class.java]
                assertEquals("en",model.locale)
                assertEquals("en",model.language)
                assertEquals("en",model.translationLanguage)
                assertEquals("Books",model.tr("Книги"))
                model.configure("ru","uk",null)
            }
            scenario.close()
            scenario=ActivityScenario.launch(MainActivity::class.java)
            scenario.onActivity { activity ->
                val model=ViewModelProvider(activity)[AppModel::class.java]
                assertEquals("ru",model.locale)
                assertEquals("ru",model.language)
                assertEquals("uk",model.translationLanguage)
                Locale.setDefault(Locale.forLanguageTag("ru"))
                model.configure("device","",null)
                assertEquals("ru",model.language)
                model.configure("en","uk",null)
            }
            scenario.close()
            scenario=ActivityScenario.launch(MainActivity::class.java)
            scenario.onActivity { activity ->
                val model=ViewModelProvider(activity)[AppModel::class.java]
                assertEquals("en",model.language)
                assertEquals("uk",model.translationLanguage)
            }
        } finally {
            scenario?.close()
            val edit=prefs.edit()
            if(oldLocale==null)edit.remove("locale")else edit.putString("locale",oldLocale)
            if(oldTarget==null)edit.remove("targetLanguage")else edit.putString("targetLanguage",oldTarget)
            check(edit.commit())
            Locale.setDefault(oldSystem)
        }
    }
    @Test fun prepareFreshLanguagePreview() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("preparePreview")=="true")
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        check(context.getSharedPreferences("settings",0).edit().remove("locale").remove("targetLanguage").commit())
    }
}
