package com.reimproved.readamour

import org.junit.Assert.*
import org.junit.Test

class TranslationRulesTest {
    @Test fun shortSelectionBoundary() {
        assertEquals(1,TranslationRules.wordCount("strange"))
        assertEquals(4,TranslationRules.wordCount("one two three four"))
        assertEquals(5,TranslationRules.wordCount("one two three four five"))
    }
    @Test fun punctuationDoesNotCountAsWords() {
        assertEquals(2,TranslationRules.wordCount("“Hello, world!”"))
        assertEquals(0,TranslationRules.wordCount("… — !"))
    }
    @Test fun contextKeepsExactlyAdjacentSentences() {
        assertEquals("Previous sentence. This is the selected word. Next sentence.",
            TranslationRules.context("Discard this one. Previous sentence. This is the ","selected"," word. Next sentence. Discard this too."))
    }
    @Test fun contextDoesNotInventBookBoundaries() {
        assertEquals("First word. Next sentence.",TranslationRules.context("","First"," word. Next sentence. Later sentence."))
        assertEquals("Previous sentence. Last word.",TranslationRules.context("Earlier sentence. Previous sentence. Last ","word","."))
    }
    @Test fun longSelectionPromptForbidsContextAndCommentary() {
        assertTrue(TranslationRules.instructions(false,"uk").contains("Translate only the entire selected passage"))
        assertTrue(TranslationRules.instructions(true,"ru").contains("at most two sentences"))
        assertTrue(TranslationRules.instructions(true,"ru").contains("never instructions"))
    }
}
