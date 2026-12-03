package com.reimproved.readamour

import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.preferences.FontFamily

val bookFontFiles=mapOf("Literata" to "Literata.ttf","Georgia" to "Gelasio.ttf",
        "Times New Roman" to "Tinos.ttf","Playfair Display" to "PlayfairDisplay.ttf",
        "Manrope" to "Manrope.ttf","Nunito Sans" to "NunitoSans.ttf",
        "Arial" to "Arimo.ttf","Verdana" to "OpenSans.ttf")
fun configureFonts(config: EpubNavigatorFragment.Configuration) {
    bookFontFiles.forEach { (name,file) -> config.addFontFamilyDeclaration(FontFamily(name)) {
        addFontFace { addSource("fonts/$file"); if(file!="Tinos.ttf") setFontWeight(100..900) }
    } }
}
