package app.conduit.android.data

/** A completed "Just show it" note. Scheduler prompts and turns asking the bot to act stay separate. */
internal data class ScheduledReport(val name: String, val body: String) {
    // A platform wrapper can surround the report. Keep it in the expanded original, but
    // leave management instructions out of previews. Only unwrap the complete matching pair.
    val briefing: String get() {
        val heading = "Cronjob Response: $name\n(job_id: "
        val separator = ")\n-------------\n\n"
        val footer = "\n\nTo stop or manage this job, send me a new message (e.g. \"stop reminder $name\")."
        if (!body.startsWith(heading) || !body.endsWith(footer)) return body
        val inner = body.removePrefix(heading).removeSuffix(footer)
        val id = inner.substringBefore(separator, "")
        if (id.isBlank() || '\n' in id) return body
        return inner.substringAfter(separator).trim().ifBlank { body }
    }

    val preview get() = MarkdownPlainText.forSpeech(briefing).lineSequence().take(6).joinToString("\n")
    val quote get() = "$name\n$briefing"
}

internal fun scheduledReport(kind: String?, text: String): ScheduledReport? {
    if (kind != "internal_notification") return null
    val normalized = text.replace("\r\n", "\n")
    val header = normalized.substringBefore('\n')
    val prefix = "[Cron job \""
    val suffix = "\" report: shown in the chat, no reply asked for]"
    if (!header.startsWith(prefix) || !header.endsWith(suffix)) return null
    val name = header.removePrefix(prefix).removeSuffix(suffix).trim()
    val body = normalized.substringAfter('\n', "").trim()
    if (name.isBlank() || body.isBlank() || '"' in name) return null
    return ScheduledReport(name, reportFileNames(body))
}

private val reportReference = Regex("""^(?:(?:[-*+]|[0-9]{1,9}[.)])\s+)?(?:@image:|@file:|MEDIA:)\s*(.+)$""")
private val reportFence = Regex("""^(`{3,}|~{3,})""")

/** Like the Apple preview, show the delivered file's name. Never turn a host path into a link. */
private fun reportFileNames(text: String): String {
    if ("@file:" !in text && "@image:" !in text && "MEDIA:" !in text) return text
    var fence: String? = null
    return text.lineSequence().joinToString("\n") { line ->
        val trimmed = line.trim()
        val open = fence
        if (open != null) {
            if (trimmed.startsWith(open) && trimmed.all { it == open.first() }) fence = null
            return@joinToString line
        }
        fence = reportFence.find(trimmed)?.value
        val raw = reportReference.matchEntire(trimmed)?.groupValues?.get(1) ?: return@joinToString line
        val path = raw.trim('`', '\'', '"', '<', '>')
        val name = path.substringAfterLast('/').substringAfterLast('\\')
            .substringBefore('?').substringBefore('#').replace('`', 'ʼ').trim()
        "`" + name.ifEmpty { "…" } + "`"
    }
}
