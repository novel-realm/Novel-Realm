package com.novelrealm.mobile.core.data.extension.lnreader.longpage

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.nodes.Comment
import org.jsoup.nodes.DataNode
import org.jsoup.nodes.Document
import org.jsoup.nodes.DocumentType
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser

private const val TEXT = 1
private const val COMMENT = 2
private const val DOCTYPE = 3
private const val FOREIGN = 4
private const val TEMPLATE = 5

/** What the standard takes off the names of the attributes of a drawing. */
private val FOREIGN_PREFIX = Regex("^(xlink|xml|xmlns):")

/**
 * Writes the tree of a page for `long-pages.js`, a flat list of JSON: the name of an element, its attributes and the
 * count of its children, which follow; a number and its values for the other nodes. Where jsoup places a node otherwise
 * than the standard, and so than cheerio, the tree has it where the standard does.
 */
internal class PageTree {
    private val out = StringBuilder("[")

    fun write(page: Document): String {
        val root = page.childNodes().filterNot { it is TextNode }

        page.placeBlanks()
        out.append(root.size)
        root.forEach(::node)

        return out.append(']').toString()
    }

    private fun node(node: Node) {
        when (node) {
            is Element -> element(node)
            is TextNode -> value(TEXT, node.wholeText)
            is DataNode -> value(TEXT, node.wholeData)
            is DocumentType -> value(DOCTYPE, node.name(), node.publicId(), node.systemId())
            is Comment -> value(COMMENT, node.data)
            // An instruction, as `<?php ?>`, is a comment to the standard.
            else -> value(COMMENT, node.outerHtml().removeSurrounding("<", ">"))
        }
    }

    private fun element(element: Element) {
        val name = element.tagName()
        val namespace = element.tag().namespace()

        if (namespace != Parser.NamespaceHtml) value(FOREIGN, namespace)

        if (name == "template") out.append(',').append(TEMPLATE)

        out.append(',').append(text(name))
        attributes(element)
        children(childrenOf(element))
    }

    private fun attributes(element: Element) {
        val isForeign = element.tag().namespace() != Parser.NamespaceHtml
        val values = element.attributes().associate { attribute ->
            attribute.key.let { if (isForeign) it.replace(FOREIGN_PREFIX, "") else it } to text(attribute.value)
        }

        out.append(',').append(JsonObject(values))
    }

    private fun children(nodes: List<Node>) {
        out.append(',').append(nodes.size)
        nodes.forEach(::node)
    }

    private fun value(kind: Int, vararg texts: String) {
        out.append(',').append(kind)
        texts.forEach { out.append(',').append(text(it)) }
    }

    private fun text(text: String) = JsonPrimitive(text.replace(STAND_IN, NOSCRIPT))
}

// The standard drops the blanks before the head, and puts those after the body inside of it.
private fun Document.placeBlanks() {
    val body = body()
    val html = body.parent() ?: return

    html.childNodes().takeWhile { it !== head() }.filterIsInstance<TextNode>().forEach(Node::remove)

    val late = html.childNodes().dropWhile { it !== body } + childNodes().dropWhile { it !== html }

    late.filterIsInstance<TextNode>().forEach { body.appendChild(it) }
}

// jsoup may leave a text in several pieces, which the standard holds as one.
private fun childrenOf(element: Element): List<Node> {
    val nodes = element.childNodes()

    if ((1..<nodes.size).none { nodes[it] is TextNode && nodes[it - 1] is TextNode }) return nodes

    return nodes.fold(mutableListOf()) { kept, node ->
        val before = kept.lastOrNull()

        if (node is TextNode && before is TextNode) kept[kept.lastIndex] = TextNode(before.wholeText + node.wholeText)
        else kept += node

        kept
    }
}
