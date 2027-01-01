package com.novelrealm.mobile.core.data.extension.identity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionNameTest {

    @Test
    fun theNameHoldsTheRepositoryAndTheIdWhateverTheAuthorPutInIt() {
        assertEquals("lnreader:DDL.com", extensionName("lnreader", "DDL.com"))
        assertEquals("a.b:%E7%AB%A0%20%3A%7C", extensionName("a.b", "章 :|"))
    }

    @Test
    fun aSiteOfTheAppIsNoExtension() {
        assertTrue(isExtensionName("lnreader:royalroad"))
        assertFalse(isExtensionName("royalroad"))
    }
}
