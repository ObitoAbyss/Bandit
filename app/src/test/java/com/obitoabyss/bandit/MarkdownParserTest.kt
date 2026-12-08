package com.obitoabyss.bandit

import com.obitoabyss.bandit.ui.InlineToken
import com.obitoabyss.bandit.ui.MarkdownBlock
import com.obitoabyss.bandit.ui.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun parseBlocks_handlesGitHubReleaseMarkdown() {
        val md = """
            ## Bandit v1.1.1

            > **Highlight:** Full Markdown support in updater!

            - **Bold item** with `code`
            - [x] Completed task
            - [ ] Pending task
            1. First step

            ---

            | Mode | Band |
            | --- | --- |
            | 5G Only | NR |

            ```
            abc123  Bandit-v1.1.1.apk
            ```
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(2, (blocks[0] as MarkdownBlock.Heading).level)
        assertTrue(blocks.any { it is MarkdownBlock.BlockQuote })
        assertTrue(blocks.any { it is MarkdownBlock.BulletItem })
        assertTrue(blocks.any { it is MarkdownBlock.TaskItem && it.checked })
        assertTrue(blocks.any { it is MarkdownBlock.TaskItem && !it.checked })
        assertTrue(blocks.any { it is MarkdownBlock.NumberedItem && it.number == "1" })
        assertTrue(blocks.any { it is MarkdownBlock.Divider })

        val table = blocks.filterIsInstance<MarkdownBlock.Table>().single()
        assertEquals(listOf("Mode", "Band"), table.headers)
        assertEquals(listOf(listOf("5G Only", "NR")), table.rows)

        val code = blocks.filterIsInstance<MarkdownBlock.CodeBlock>().single()
        assertEquals("abc123  Bandit-v1.1.1.apk", code.code)
    }

    @Test
    fun parseInline_handlesBoldItalicStrikeCodeAndLinks() {
        val tokens = MarkdownParser.parseInline(
            "See **bold**, *italic*, ~~old~~, `0x80000`, and [GitHub](https://github.com/ObitoAbyss/Bandit)."
        )
        assertTrue(tokens.any { it == InlineToken.Bold("bold") })
        assertTrue(tokens.any { it == InlineToken.Italic("italic") })
        assertTrue(tokens.any { it == InlineToken.Strike("old") })
        assertTrue(tokens.any { it == InlineToken.Code("0x80000") })
        assertTrue(tokens.any { it == InlineToken.Link("GitHub", "https://github.com/ObitoAbyss/Bandit") })
    }
}
