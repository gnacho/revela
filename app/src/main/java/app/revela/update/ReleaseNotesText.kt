package app.revela.update

/**
 * Release notes as plain text for the update dialog (#375).
 *
 * GitHub release notes are Markdown, and the dialog is a plain [androidx.compose.material3.Text],
 * so `**bold**` showed with its asterisks. This drops the inline markup that release notes
 * actually use and leaves everything else alone: text without markup comes out unchanged
 * apart from line endings and surrounding blank space. It is not a Markdown renderer, and
 * lists stay as they are because `- item` already reads well as text.
 */
internal fun plainReleaseNotes(markdown: String): String = markdown
    .lineSequence() // also splits on \r\n, which is what GitHub sends
    .map(::plainLine)
    .joinToString("\n")
    .trim()

private val HEADING = Regex("^#{1,6}\\s+")
private val STAR_BULLET = Regex("^(\\s*)\\*\\s+")
private val LINK = Regex("\\[([^\\]]+)]\\([^)\\s]+\\)")
private val BOLD = Regex("(\\*\\*|__)(?=\\S)(.+?)(?<=\\S)\\1")
private val CODE = Regex("`([^`]+)`")

private fun plainLine(line: String): String = line
    .replace(HEADING, "")
    .replace(STAR_BULLET, "$1- ")
    .replace(LINK, "$1")
    .replace(BOLD, "$2")
    .replace(CODE, "$1")
