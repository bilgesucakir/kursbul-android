package com.kursbul.app.feature.search

import com.kursbul.app.R
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiError
import org.junit.Assert.assertEquals
import org.junit.Test

class ReportErrorTest {
    @Test
    fun anAlreadyReportedTargetHasItsOwnSentence() {
        assertEquals(ErrorText.Plain(R.string.report_already), ApiError(409, "ALREADY_REPORTED").toReportErrorText())
    }

    @Test
    fun theRestUseTheUsualTexts() {
        assertEquals(ErrorText.Plain(R.string.error_generic), ApiError(404, "COURSE_NOT_FOUND").toReportErrorText())
    }
}
