// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/library/model/LibrarySortMode.kt.
// Modified for Novel Realm: no tracker mean, as the app has no tracker; the sort of a category is read from its flags
// by the category's own model.
package com.novelrealm.mobile.core.preference.library

import java.text.Collator
import java.util.Locale

private const val TYPE_MASK = 0b00111100L
private const val DIRECTION_MASK = 0b01000000L
private const val SEPARATOR = ","

/** How the library orders a category, kept in its flags and, for the library as a whole, as a preference. */
data class LibrarySort(val type: Type, val direction: Direction) : FlagWithMask {

    override val flag: Long
        get() = type + direction

    override val mask: Long
        get() = type.mask or direction.mask

    val isAscending: Boolean
        get() = direction == Direction.Ascending

    sealed class Type(override val flag: Long) : FlagWithMask {

        override val mask: Long = TYPE_MASK

        data object Alphabetical : Type(flag = 0b00000000)
        data object LastRead : Type(flag = 0b00000100)
        data object LastUpdate : Type(flag = 0b00001000)
        data object UnreadCount : Type(flag = 0b00001100)
        data object TotalChapters : Type(flag = 0b00010000)
        data object LatestChapter : Type(flag = 0b00010100)
        data object ChapterFetchDate : Type(flag = 0b00011000)
        data object DateAdded : Type(flag = 0b00011100)
        data object Random : Type(flag = 0b00111100)

        companion object {
            fun valueOf(flag: Long): Type = types.find { type -> type.flag == flag and type.mask } ?: default.type
        }
    }

    sealed class Direction(override val flag: Long) : FlagWithMask {

        override val mask: Long = DIRECTION_MASK

        data object Ascending : Direction(flag = 0b01000000)
        data object Descending : Direction(flag = 0b00000000)

        companion object {
            fun valueOf(flag: Long): Direction =
                directions.find { direction -> direction.flag == flag and direction.mask } ?: default.direction
        }
    }

    object Serializer {
        fun deserialize(serialized: String): LibrarySort = LibrarySort.deserialize(serialized)

        fun serialize(value: LibrarySort): String = value.serialize()
    }

    companion object {
        private val names by lazy {
            mapOf(
                Type.Alphabetical to "ALPHABETICAL",
                Type.LastRead to "LAST_READ",
                Type.LastUpdate to "LAST_MANGA_UPDATE",
                Type.UnreadCount to "UNREAD_COUNT",
                Type.TotalChapters to "TOTAL_CHAPTERS",
                Type.LatestChapter to "LATEST_CHAPTER",
                Type.ChapterFetchDate to "CHAPTER_FETCH_DATE",
                Type.DateAdded to "DATE_ADDED",
                Type.Random to "RANDOM",
            )
        }

        val types by lazy { names.keys }
        val directions by lazy { setOf(Direction.Ascending, Direction.Descending) }
        val default = LibrarySort(Type.Alphabetical, Direction.Ascending)

        fun valueOf(flag: Long?): LibrarySort =
            if (flag == null) default else LibrarySort(Type.valueOf(flag), Direction.valueOf(flag))

        // Mihon's names, the type then the direction; a name no type has reads as the default type.
        fun deserialize(serialized: String): LibrarySort {
            val values = serialized.split(SEPARATOR)

            if (values.size < 2) return default

            val type = names.entries.firstOrNull { it.value == values[0] }?.key ?: Type.Alphabetical
            val direction = if (values[1] == ASCENDING) Direction.Ascending else Direction.Descending

            return LibrarySort(type, direction)
        }

        private const val ASCENDING = "ASCENDING"
        private const val DESCENDING = "DESCENDING"
    }

    fun serialize(): String = "${names.getValue(type)}$SEPARATOR${if (isAscending) ASCENDING else DESCENDING}"
}

/** The locale's title order, ignoring accents and case. Each worker gets its own collator. */
internal fun titleCollator(): Collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
