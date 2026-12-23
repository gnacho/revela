package app.revela.update

import kotlin.test.Test
import kotlin.test.assertEquals

/** The update dialog shows release notes without their Markdown markup (#375). */
class ReleaseNotesTextTest {

    @Test
    fun plainTextIsUnchanged() {
        val notes = "Fixes a crash.\n\n- One thing\n- Another, with 2 * 3 = 6, 2 ** 3 ** 2 and a_b_c.\n\nThat is all."
        assertEquals(notes, plainReleaseNotes(notes))
    }

    @Test
    fun boldLosesItsMarkers() {
        assertEquals(
            "If you have 0.1.11 or older, read this first. Then this.",
            plainReleaseNotes("**If you have 0.1.11 or older, read this first.** Then __this__."),
        )
    }

    @Test
    fun inlineCodeLosesItsBackticks() {
        assertEquals("new ID (club.cloudless.revela)", plainReleaseNotes("new ID (`club.cloudless.revela`)"))
    }

    @Test
    fun linksKeepOnlyTheirText() {
        assertEquals(
            "See the README for details.",
            plainReleaseNotes("See the [README](https://github.com/gnacho/revela#readme) for details."),
        )
    }

    @Test
    fun headingsLoseTheirHashes() {
        assertEquals("What changed\n\n- A fix", plainReleaseNotes("## What changed\n\n- A fix"))
    }

    @Test
    fun starBulletsBecomeDashes() {
        assertEquals("- One\n  - Nested", plainReleaseNotes("* One\n  * Nested"))
    }

    @Test
    fun windowsLineEndingsAndOuterBlankSpaceGo() {
        assertEquals("A\n\nB", plainReleaseNotes("\r\nA\r\n\r\nB\r\n  "))
    }
}
