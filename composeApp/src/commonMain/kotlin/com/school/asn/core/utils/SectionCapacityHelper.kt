package com.school.asn.core.utils

import com.school.asn.core.database.entity.StudentEntity

data class ClassSectionConfig(
    val seatLimit: Int = 50,
    val sections: List<String> = emptyList()
) {
    val isDivided: Boolean get() = sections.isNotEmpty()
    val totalCapacity: Int get() = seatLimit * maxOf(1, sections.size)
}

object SectionCapacityHelper {

    fun parse(raw: String): ClassSectionConfig {
        val trimmed = raw.trim()
        if (trimmed.startsWith("CAP:")) {
            val body = trimmed.removePrefix("CAP:")
            val parts = body.split("|")
            val cap = parts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(1, 500) ?: 50
            val secs = parts.getOrNull(1)
                ?.split(",")
                ?.map { it.trim().uppercase() }
                ?.filter { it.isNotEmpty() }
                ?.distinct()
                .orEmpty()
            return ClassSectionConfig(seatLimit = cap, sections = secs)
        }
        // Legacy "A, B" or blank starts unsplit with default 50 seats
        return ClassSectionConfig(seatLimit = 50, sections = emptyList())
    }

    fun encode(seatLimit: Int, sections: List<String>): String {
        val safeCap = seatLimit.coerceIn(1, 500)
        val cleanSecs = sections.map { it.trim().uppercase() }.filter { it.isNotEmpty() }.distinct()
        return if (cleanSecs.isEmpty()) "CAP:$safeCap" else "CAP:$safeCap|${cleanSecs.joinToString(",")}"
    }

    fun nextSectionsAfterDivide(current: List<String>): List<String> {
        if (current.isEmpty()) return listOf("A", "B")
        val lastChar = current.last().firstOrNull()?.uppercaseChar() ?: 'B'
        val nextChar = if (lastChar < 'Z') (lastChar.code + 1).toChar() else 'Z'
        return (current + nextChar.toString()).distinct()
    }

    fun pickOpenSection(
        classStudents: List<StudentEntity>,
        config: ClassSectionConfig
    ): String {
        if (!config.isDivided) return ""
        for (sec in config.sections) {
            val count = classStudents.count { it.section.equals(sec, ignoreCase = true) }
            if (count < config.seatLimit) return sec
        }
        return config.sections.last()
    }

    /**
     * Option 1: Fill Section A first (Roll 1..seatLimit -> A, next -> B, etc.)
     */
    fun distributeFillFirst(
        classStudents: List<StudentEntity>,
        seatLimit: Int,
        sections: List<String>
    ): List<StudentEntity> {
        if (sections.isEmpty()) return classStudents
        val sorted = classStudents.sortedWith(
            compareBy<StudentEntity>(
                { it.rollNo.filter { ch -> ch.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE },
                { it.id }
            )
        )
        return sorted.mapIndexed { idx, st ->
            val secIdx = (idx / seatLimit).coerceAtMost(sections.lastIndex)
            st.copy(section = sections[secIdx])
        }
    }
}
