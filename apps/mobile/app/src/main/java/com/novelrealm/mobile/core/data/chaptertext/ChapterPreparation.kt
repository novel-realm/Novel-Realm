package com.novelrealm.mobile.core.data.chaptertext

/** What makes a chapter ready to open beyond its text, off the main thread: its words shaped with the reader's type. */
fun interface ChapterPreparation {

    /** Shapes the words of [content], the text of the local chapter [chapterId], from the paragraph [block]. */
    fun shapeText(chapterId: Long, content: String, block: Int)
}
