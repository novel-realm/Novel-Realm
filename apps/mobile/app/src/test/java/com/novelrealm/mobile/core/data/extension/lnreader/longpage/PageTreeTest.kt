package com.novelrealm.mobile.core.data.extension.lnreader.longpage

import org.junit.Assert.assertEquals
import org.junit.Test

/** The trees are those of the parser of cheerio on the same pages. */
class PageTreeTest {

    private fun body(nodes: String, count: Int) = """[1,"html",{},2,"head",{},0,"body",{},$count,$nodes]"""

    @Test
    fun aPageKeepsItsAttributesItsTextsAndTheNameOfItsKind() {
        assertEquals("""[2,3,"html","","","html",{"lang":"en"},2,"head",{},0,"body",{},1,""" +
            """"a",{"href":"/1","class":"x"},2,1,"One & ","b",{},1,1,"two"]""",
            pageTree("<!DOCTYPE html>\n<html lang=en><a href='/1' CLASS=x>One &amp; <b>two</b></a></html>"))
    }

    @Test
    fun theInsideOfANoscriptIsOneText() {
        assertEquals(body(""""noscript",{},1,1,"<img src=\"/1.jpg\">"""", 1),
            pageTree("""<body><noscript><img src="/1.jpg"></noscript>"""))
    }

    @Test
    fun theLinesEndAsTheStandardEndsThem() {
        assertEquals(body(""""pre",{"title":"a\nb"},1,1,"One\nTwo\nThree"""", 1),
            pageTree("<body><pre title='a\r\nb'>One\r\nTwo\rThree</pre>"))
    }

    @Test
    fun theLinkOfADrawingLosesItsPrefix() {
        val svg = "http://www.w3.org/2000/svg"

        assertEquals(body("""4,"$svg","svg",{},1,4,"$svg","use",{"href":"#star"},0""", 1),
            pageTree("<body><svg><use xlink:href='#star'></use></svg>"))
    }

    @Test
    fun theBlanksAfterTheBodyGoInsideOfIt() {
        assertEquals(body(""""p",{},1,1,"End",1,"\n\n"""", 2), pageTree("<html><body><p>End</p></body>\n</html>\n"))
    }
}
