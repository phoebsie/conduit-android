package app.conduit.android.ui

import app.conduit.android.data.*
import app.conduit.android.proto.Parse
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduledReportTest {
    private val note = "[Cron job \"Daily\" report: shown in the chat, no reply asked for]\r\n\r\n# Plan\n- Walk"

    @Test fun onlyCompletedReports() {
        assertEquals(ScheduledReport("Daily", "# Plan\n- Walk"), scheduledReport("internal_notification", note))
        assertNull(scheduledReport("cron_job", note))
        assertNull(scheduledReport(null, note))
        assertNull(scheduledReport("internal_notification", "Failed"))
        assertNull(scheduledReport("internal_notification", note.substringBefore('\r')))
    }

    @Test fun consecutiveReportsStaySeparateAndRespectVisibility() {
        val rows = Parse.transcript(buildJsonArray {
            for (id in 1..2) addJsonObject {
                put("role", "user")
                put("id", id)
                put("display_kind", "internal_notification")
                put("content", note.replace("Daily", "Job $id"))
            }
        })
        assertEquals(listOf("Job 1", "Job 2"), rows.map { scheduledReport(it.displayKind, it.text)?.name })
        assertEquals(rows, ChatCronReports.visibleMessages(rows, true))
        assertEquals(emptyList<Any>(), ChatCronReports.visibleMessages(rows, false))
        assertEquals(false, ChatDeviceSettingsValues.read().openReportsInFull)
        assertEquals(true, ChatDeviceSettingsValues.read(openReportsInFull = true).openReportsInFull)
    }

    @Test fun foldedPreviewKeepsTheFullMarkdownForExpansion() {
        val report = scheduledReport("internal_notification", note + "\n1\n2\n3\n4\n5")!!
        assertEquals("Plan\nWalk\n1\n2\n3\n4", report.preview)
        assertEquals("# Plan\n- Walk\n1\n2\n3\n4\n5", report.body)
    }

    @Test fun onlyAnExactManagementWrapperIsSkipped() {
        val body = "Cronjob Response: Review\n(job_id: demo)\n-------------\n\n# Week\n\n" +
            "To stop or manage this job, send me a new message (e.g. \"stop reminder Review\")."
        val report = ScheduledReport("Review", body)
        assertEquals("Week", report.preview)
        assertEquals("Review\n# Week", report.quote)
        assertEquals(body, report.body)
        assertEquals(body, ScheduledReport("Other", body).briefing)
        assertEquals(body + "!", report.copy(body = body + "!").briefing)
    }

    @Test fun fileReferencesShowNamesWithoutMakingHostPathsReadableOrQuotable() {
        val files = "@file:\"/demo/week one.pdf\"\n- @image:`/demo/plot.png`\nMEDIA:/demo/voice.wav"
        val report = scheduledReport("internal_notification", note.substringBefore('\r') + "\n" + files)!!
        assertEquals("`week one.pdf`\n`plot.png`\n`voice.wav`", report.body)
        for (surface in listOf(report.preview, report.quote, report.briefing)) {
            assertEquals(false, surface.contains("/demo/"))
        }
        val example = "```text\n@file:example.pdf\n```"
        assertEquals(example, scheduledReport("internal_notification", note.substringBefore('\r') + "\n" + example)?.body)
    }
}
