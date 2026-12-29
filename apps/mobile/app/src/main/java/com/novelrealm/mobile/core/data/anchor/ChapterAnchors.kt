package com.novelrealm.mobile.core.data.anchor

import com.novelrealm.mobile.core.ui.readertext.chapterBlocks
import com.novelrealm.mobile.core.ui.readertext.isServerWhitespace
import kotlin.math.abs

/**
 * The anchors of one chapter as the app holds its [content] now: the hash of each paragraph of [chapterBlocks],
 * computed once, to write the anchor of a passage and to find where a stored one lands. Never the reader's display
 * blocks, whose fallback for a chapter of blank lines the server does not have.
 */
class ChapterAnchors(val content: String) {

    /** The paragraphs as the server splits them, which a quote and the excerpt of a comment are cut from. */
    val blocks: List<String> = chapterBlocks(content)

    val hashes: List<String> = blocks.map(::blockHash)

    private val indexesByHash: Map<String, List<Int>> = hashes.indices.groupBy(hashes::get)

    fun anchorAt(index: Int): AnchorTrio =
        AnchorTrio(hashes[index], previousHash = hashes.getOrNull(index - 1), nextHash = hashes.getOrNull(index + 1))

    /** The hash of the passage from the paragraph at [first] to the one at [last], both included. */
    fun rangeHashOf(first: Int, last: Int): String = rangeHash(hashes.subList(first, last + 1))

    /** The excerpt a comment keeps of the paragraph at [index]. */
    fun excerptAt(index: Int): String = excerptOf(blocks[index])

    /**
     * Where [anchor], as stored, lands now. A passage over several paragraphs is found whole, by the hash of its
     * range, nearest its stored index (`PassageAnchorService.ChapterAnchors`): one of its paragraphs edited, it is
     * gone. A passage of one paragraph resolves as [resolve] says.
     */
    fun locate(anchor: StoredAnchor): AnchorResolution {
        val rangeHash = anchor.rangeHash

        if (anchor.blockCount <= 1 || rangeHash == null) return resolve(anchor.blockIndex, anchor.trio)

        val width = anchor.blockCount
        val start = indexesByHash[anchor.textHash].orEmpty()
            .filter { it <= hashes.size - width && rangeHashOf(it, it + width - 1) == rangeHash }
            .minByOrNull { abs(it - anchor.blockIndex) }

        return start?.let(AnchorResolution::Exact) ?: AnchorResolution.Orphan
    }

    /**
     * Where [anchor], written on the paragraph then at [storedIndex], lands now. A copy of its paragraph that kept a
     * neighbour first, the one that kept the most, then in the server's order (`ChapterCatalogService.resolveBlock`).
     * Else the paragraph edited since between both its neighbours. Else a copy that kept no neighbour but stands near
     * its index, within [NEIGHBOUR_RADIUS]. Else a guess beside one of its neighbours, near its index or beside the
     * only copy of that neighbour. Else, as on the server, the first copy elsewhere; else nothing. An identical line
     * far away never beats the neighbours of the edited one, and a guess beside a common line far away is no guess.
     */
    fun resolve(storedIndex: Int, anchor: AnchorTrio): AnchorResolution {
        val order = serverOrder(storedIndex)
        val copies = indexesByHash[anchor.textHash].orEmpty()

        if (anchor.previousHash == null && anchor.nextHash == null) {
            return copies.minWithOrNull(order)?.let(AnchorResolution::Exact) ?: AnchorResolution.Orphan
        }

        val slots = slotsBesideNeighbours(anchor)
        val kept = copies.filter { neighboursKept(it, anchor) > 0 }
            .minWithOrNull(compareByDescending<Int> { neighboursKept(it, anchor) }.then(order))
        val framed = slots.filter { neighboursKept(it, anchor) == BOTH_NEIGHBOURS }.minWithOrNull(order)
        val nearCopy = copies.filter { isNear(it, storedIndex) }.minWithOrNull(order)
        val beside = slots.filter { isNear(it, storedIndex) || isBesideALoneNeighbour(it, anchor) }
            .minWithOrNull(order)

        return when {
            kept != null -> AnchorResolution.Exact(kept)
            framed != null -> AnchorResolution.Edited(framed)
            nearCopy != null -> AnchorResolution.Exact(nearCopy)
            beside != null -> AnchorResolution.Approximate(beside)
            else -> copies.minWithOrNull(order)?.let(AnchorResolution::Exact) ?: AnchorResolution.Orphan
        }
    }

    /**
     * How many of the paragraphs around [index] are still the anchor's neighbours, an edge of the chapter included. An
     * anchor written before the neighbours were kept has neither, and then tells no paragraph from another: only a
     * chapter of a single paragraph has no neighbour at all.
     */
    private fun neighboursKept(index: Int, anchor: AnchorTrio): Int {
        if (anchor.previousHash == null && anchor.nextHash == null) return 0

        val previousKept = hashes.getOrNull(index - 1) == anchor.previousHash
        val nextKept = hashes.getOrNull(index + 1) == anchor.nextHash

        return listOf(previousKept, nextKept).count { it }
    }

    /**
     * The paragraphs right after a copy of the previous neighbour and right before a copy of the next one. A paragraph
     * that is itself one of the neighbours is no candidate: when the two neighbours now touch, the anchored paragraph
     * was removed.
     */
    private fun slotsBesideNeighbours(anchor: AnchorTrio): List<Int> {
        val afterPrevious = anchor.previousHash?.let(indexesByHash::get).orEmpty().map { it + 1 }
        val beforeNext = anchor.nextHash?.let(indexesByHash::get).orEmpty().map { it - 1 }

        return (afterPrevious + beforeNext).distinct()
            .filter { it in hashes.indices && hashes[it] != anchor.previousHash && hashes[it] != anchor.nextHash }
    }

    /**
     * Whether the paragraph at [index] follows the only copy of the anchor's previous neighbour in the chapter, or
     * comes before the only copy of its next one: a neighbour found once places the paragraph beside it, however far.
     */
    private fun isBesideALoneNeighbour(index: Int, anchor: AnchorTrio): Boolean {
        val afterLonePrevious = isLone(anchor.previousHash) && hashes.getOrNull(index - 1) == anchor.previousHash
        val beforeLoneNext = isLone(anchor.nextHash) && hashes.getOrNull(index + 1) == anchor.nextHash

        return afterLonePrevious || beforeLoneNext
    }

    private fun isLone(hash: String?): Boolean = hash != null && indexesByHash[hash]?.size == 1

    /**
     * The server's order of the candidates: the stored index, then its neighbours one step further each time up to
     * [NEIGHBOUR_RADIUS], the earlier first, then the rest of the chapter from its start.
     */
    private fun serverOrder(storedIndex: Int): Comparator<Int> =
        compareBy<Int> { index -> abs(index - storedIndex).takeIf { it <= NEIGHBOUR_RADIUS } ?: Int.MAX_VALUE }
            .thenBy { it }

    private fun isNear(index: Int, storedIndex: Int): Boolean = abs(index - storedIndex) <= NEIGHBOUR_RADIUS
}

/**
 * The start of a paragraph as a comment keeps it, the server's `PassageAnchorService.excerptOf`: the whole paragraph
 * when short enough, else its first characters and an ellipsis, without cutting a character in two.
 */
fun excerptOf(block: String): String {
    val cleaned = block.trim(::isServerWhitespace)

    if (cleaned.length <= MAX_EXCERPT_LENGTH) return cleaned

    val end = (MAX_EXCERPT_LENGTH - ELLIPSIS.length).let { if (cleaned[it - 1].isHighSurrogate()) it - 1 else it }

    return cleaned.substring(0, end) + ELLIPSIS
}

/** The longest excerpt the server keeps of a paragraph, its ellipsis included. */
const val MAX_EXCERPT_LENGTH = 150

private const val ELLIPSIS = "…"

private const val NEIGHBOUR_RADIUS = 5

private const val BOTH_NEIGHBOURS = 2
