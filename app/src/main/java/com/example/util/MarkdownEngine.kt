package com.example.util

data class MarkdownRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val code: Boolean = false
)

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val runs: List<MarkdownRun>) : MarkdownBlock
    data class Paragraph(val runs: List<MarkdownRun>) : MarkdownBlock
    data class BulletItem(val runs: List<MarkdownRun>) : MarkdownBlock
    data class NumberedItem(val number: String, val runs: List<MarkdownRun>) : MarkdownBlock
    data class BlockQuote(val runs: List<MarkdownRun>) : MarkdownBlock
    data object Divider : MarkdownBlock
    data object SpacerLine : MarkdownBlock
}

object MarkdownEngine {

    private val dividerRegex = Regex("^([-*_])\\1{2,}$")
    private val numberedRegex = Regex("^(\\d+[.)])\\s+(.*)$")

    fun parseBlocks(source: String): List<MarkdownBlock> {
        if (source.isEmpty()) return emptyList()
        val lines = source.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        return lines.map { rawLine ->
            val trimmed = rawLine.trim()
            when {
                trimmed.isEmpty() -> MarkdownBlock.SpacerLine
                dividerRegex.matches(trimmed) -> MarkdownBlock.Divider
                trimmed.startsWith("### ") -> MarkdownBlock.Heading(3, parseInline(trimmed.drop(4)))
                trimmed.startsWith("## ") -> MarkdownBlock.Heading(2, parseInline(trimmed.drop(3)))
                trimmed.startsWith("# ") -> MarkdownBlock.Heading(1, parseInline(trimmed.drop(2)))
                trimmed.startsWith("> ") -> MarkdownBlock.BlockQuote(parseInline(trimmed.drop(2)))
                trimmed == ">" -> MarkdownBlock.BlockQuote(listOf(MarkdownRun("")))
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    MarkdownBlock.BulletItem(parseInline(trimmed.drop(2)))
                }
                else -> {
                    val numMatch = numberedRegex.matchEntire(trimmed)
                    if (numMatch != null) {
                        MarkdownBlock.NumberedItem(
                            number = numMatch.groupValues[1],
                            runs = parseInline(numMatch.groupValues[2])
                        )
                    } else {
                        MarkdownBlock.Paragraph(parseInline(rawLine))
                    }
                }
            }
        }
    }

    fun hasMarkdownSyntax(source: String): Boolean {
        if (source.isBlank()) return false
        return source.contains("**") ||
            source.contains("__") ||
            source.contains("~~") ||
            source.contains('`') ||
            source.contains('*') ||
            source.lines().any { line ->
                val t = line.trim()
                t.startsWith("# ") || t.startsWith("## ") || t.startsWith("### ") ||
                    t.startsWith("> ") || t.startsWith("- ") || t.startsWith("* ") ||
                    dividerRegex.matches(t) || numberedRegex.matches(t)
            }
    }

    fun parseInline(
        text: String,
        baseBold: Boolean = false,
        baseItalic: Boolean = false,
        baseUnderline: Boolean = false,
        baseStrikethrough: Boolean = false
    ): List<MarkdownRun> {
        if (text.isEmpty()) return emptyList()
        val out = mutableListOf<MarkdownRun>()
        val buffer = StringBuilder()
        var idx = 0

        fun flushBuffer() {
            if (buffer.isNotEmpty()) {
                out.add(
                    MarkdownRun(
                        text = buffer.toString(),
                        bold = baseBold,
                        italic = baseItalic,
                        underline = baseUnderline,
                        strikethrough = baseStrikethrough,
                        code = false
                    )
                )
                buffer.clear()
            }
        }

        while (idx < text.length) {
            val ch = text[idx]
            if (ch == '\\' && idx + 1 < text.length && text[idx + 1] in charArrayOf('*', '_', '~', '`', '\\')) {
                buffer.append(text[idx + 1])
                idx += 2
                continue
            }

            // Inline code span: `...`
            if (ch == '`') {
                val close = text.indexOf('`', startIndex = idx + 1)
                if (close > idx + 1) {
                    flushBuffer()
                    out.add(
                        MarkdownRun(
                            text = text.substring(idx + 1, close),
                            bold = baseBold,
                            italic = baseItalic,
                            underline = baseUnderline,
                            strikethrough = baseStrikethrough,
                            code = true
                        )
                    )
                    idx = close + 1
                    continue
                }
            }

            // Bold + Italic: ***...***
            if (text.startsWith("***", idx)) {
                val close = findClosingDelimiter(text, "***", idx + 3)
                if (close > idx + 3) {
                    flushBuffer()
                    out.addAll(
                        parseInline(
                            text.substring(idx + 3, close),
                            baseBold = true,
                            baseItalic = true,
                            baseUnderline = baseUnderline,
                            baseStrikethrough = baseStrikethrough
                        )
                    )
                    idx = close + 3
                    continue
                }
            }

            // Bold: **...**
            if (text.startsWith("**", idx)) {
                val close = findClosingDelimiter(text, "**", idx + 2)
                if (close > idx + 2) {
                    flushBuffer()
                    out.addAll(
                        parseInline(
                            text.substring(idx + 2, close),
                            baseBold = true,
                            baseItalic = baseItalic,
                            baseUnderline = baseUnderline,
                            baseStrikethrough = baseStrikethrough
                        )
                    )
                    idx = close + 2
                    continue
                }
            }

            // Underline: __...__
            if (text.startsWith("__", idx)) {
                val close = findClosingDelimiter(text, "__", idx + 2)
                if (close > idx + 2) {
                    flushBuffer()
                    out.addAll(
                        parseInline(
                            text.substring(idx + 2, close),
                            baseBold = baseBold,
                            baseItalic = baseItalic,
                            baseUnderline = true,
                            baseStrikethrough = baseStrikethrough
                        )
                    )
                    idx = close + 2
                    continue
                }
            }

            // Strikethrough: ~~...~~
            if (text.startsWith("~~", idx)) {
                val close = findClosingDelimiter(text, "~~", idx + 2)
                if (close > idx + 2) {
                    flushBuffer()
                    out.addAll(
                        parseInline(
                            text.substring(idx + 2, close),
                            baseBold = baseBold,
                            baseItalic = baseItalic,
                            baseUnderline = baseUnderline,
                            baseStrikethrough = true
                        )
                    )
                    idx = close + 2
                    continue
                }
            }

            // Italic: *...*
            if (ch == '*' && (idx + 1 < text.length && text[idx + 1] != ' ')) {
                val close = findClosingSingleAsterisk(text, idx + 1)
                if (close > idx + 1) {
                    flushBuffer()
                    out.addAll(
                        parseInline(
                            text.substring(idx + 1, close),
                            baseBold = baseBold,
                            baseItalic = true,
                            baseUnderline = baseUnderline,
                            baseStrikethrough = baseStrikethrough
                        )
                    )
                    idx = close + 1
                    continue
                }
            }

            buffer.append(ch)
            idx++
        }
        flushBuffer()
        return out
    }

    private fun findClosingDelimiter(text: String, delim: String, searchFrom: Int): Int {
        var pos = searchFrom
        while (pos < text.length) {
            val found = text.indexOf(delim, pos)
            if (found < 0) return -1
            if (found > searchFrom && text[found - 1] != '\\') return found
            pos = found + delim.length
        }
        return -1
    }

    private fun findClosingSingleAsterisk(text: String, searchFrom: Int): Int {
        var pos = searchFrom
        while (pos < text.length) {
            val found = text.indexOf('*', pos)
            if (found < 0) return -1
            val notEscaped = text[found - 1] != '\\'
            val notDouble = !(found + 1 < text.length && text[found + 1] == '*') && text[found - 1] != '*'
            val notPrecededBySpace = text[found - 1] != ' '
            if (found > searchFrom && notEscaped && notDouble && notPrecededBySpace) {
                return found
            }
            pos = found + 1
        }
        return -1
    }
}
