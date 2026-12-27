package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ReportGapsTest {
    private val car = "1234567"
    private val full = ResponderFillDraft(
        vehiclePlate = car,
        odometerStart = "1000",
        odometerEnd = "1006",
        route = "דרך צומת גלילות",
        treatmentDetail = "הכוונת תנועה עד הגעת הגרר ופינוי הנתיב",
    )

    private fun fields(draft: ResponderFillDraft, cars: List<String> = listOf(car)) = reportGaps(draft, cars).keys.toList()

    @Test
    fun `a full report misses nothing`() = assertEquals(emptyList<ReportField>(), fields(full))

    @Test
    fun `an empty report misses every required field in form order`() = assertEquals(
        listOf(ReportField.CAR, ReportField.ODOMETER_START, ReportField.ODOMETER_END, ReportField.ROUTE, ReportField.DETAIL),
        fields(ResponderFillDraft()),
    )

    @Test
    fun `whoever rode along without a car is not asked about car and odometer`() = assertEquals(
        emptyList<ReportField>(),
        fields(full.copy(vehiclePlate = "", odometerStart = "", odometerEnd = ""), cars = emptyList()),
    )

    @Test
    fun `an end reading below the start counts as missing, with its reason`() {
        val gaps = reportGaps(full.copy(odometerEnd = "999"), listOf(car))
        assertEquals(mapOf(ReportField.ODOMETER_END to ODOMETER_ORDER_ERROR), gaps)
    }

    @Test
    fun `an equal pair of readings is allowed`() = assertEquals(emptyList<ReportField>(), fields(full.copy(odometerEnd = "1000")))

    @Test
    fun `24 characters are too few and 25 are enough, spaces around them aside`() {
        assertEquals(listOf(ReportField.DETAIL), fields(full.copy(treatmentDetail = "  " + "א".repeat(24) + "  ")))
        assertEquals(emptyList<ReportField>(), fields(full.copy(treatmentDetail = "א".repeat(25))))
    }

    @Test
    fun `one or two missing fields open the drawer with only them`() {
        val one = startedReportProgress(listOf(ReportField.ODOMETER_END))
        assertEquals("חסר: מד אוץ סיום", one.line)
        assertEquals(listOf(ReportField.ODOMETER_END), one.asked)
        val two = startedReportProgress(listOf(ReportField.ODOMETER_END, ReportField.ROUTE))
        assertEquals("השלמת מד אוץ סיום ונתיב נסיעה", two.actionName)
        assertEquals(2, two.asked.size)
    }

    @Test
    fun `more missing fields, or none, open the whole report`() {
        val many = startedReportProgress(listOf(ReportField.ODOMETER_END, ReportField.ROUTE, ReportField.DETAIL))
        assertEquals(REPORT_STARTED, many)
        val none = startedReportProgress(emptyList())
        assertEquals("מלא, נשאר לסיים", none.line)
        assertEquals(emptyList<ReportField>(), none.asked)
    }

    @Test
    fun `a shift event needs road, place and detail but no number`() {
        val draft = ShiftBornFillDraft()
        assertEquals(listOf(ReportField.ROAD, ReportField.LOCATION, ReportField.DETAIL), shiftReportGaps(draft).keys.toList())
        val ready = draft.copy(roadId = "r", location = "גלילות", treatmentDetail = "א".repeat(25))
        assertEquals(emptyMap<ReportField, String>(), shiftReportGaps(ready))
    }

    @Test
    fun `a shift event opens the drawer only for one missing field`() {
        assertEquals(listOf(ReportField.LOCATION), shiftReportProgress(listOf(ReportField.LOCATION)).asked)
        val two = shiftReportProgress(listOf(ReportField.LOCATION, ReportField.DETAIL))
        assertEquals("חסר: מיקום · פירוט הטיפול", two.line)
        assertEquals(emptyList<ReportField>(), two.asked)
        assertEquals("מוכן לסיום", shiftReportProgress(emptyList()).line)
    }

    @Test
    fun `the front page speaks in singular about one thing`() {
        assertEquals("אירוע אחד\nממתין לתיעוד שלך", waitingSentence(1, 0))
        assertEquals("משמרת אחת\nממתינה לתיעוד שלך", waitingSentence(0, 1))
        assertEquals("אירוע אחד ומשמרת אחת\nממתינים לתיעוד שלך", waitingSentence(1, 1))
        assertEquals("3 אירועים ושתי משמרות\nממתינים לתיעוד שלך", waitingSentence(3, 2))
    }

    @Test
    fun `a shift says how many of its events are left`() {
        assertEquals("נשאר אירוע אחד לתיעוד", shiftEventsLeftLine(1))
        assertEquals("נשארו 3 אירועים לתיעוד", shiftEventsLeftLine(3))
    }
}
