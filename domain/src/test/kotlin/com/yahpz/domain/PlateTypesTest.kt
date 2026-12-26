package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors web `plateTypes.test.ts` and the plate rules of `treatedPlates.test.ts`. */
class PlateTypesTest {
    @Test
    fun yellowTakesFiveToEightDigits() {
        assertEquals("יש להזין 5 עד 8 ספרות.", plateInputError(PlateType.YELLOW, "1234"))
        assertNull(plateInputError(PlateType.YELLOW, "12345"))
        assertEquals("12-345", storedPlateNumber(PlateType.YELLOW, "12345"))
        assertEquals("123-456", storedPlateNumber(PlateType.YELLOW, "123456"))
        assertEquals("123-45-678", storedPlateNumber(PlateType.YELLOW, "12345678"))
    }

    @Test
    fun letteredTypesAreSavedWithTheirLetters() {
        assertEquals("צ-1234567", storedPlateNumber(PlateType.MILITARY, "1234567"))
        assertEquals("מ-12345", storedPlateNumber(PlateType.POLICE, "12-345"))
        assertEquals("מצ-123", storedPlateNumber(PlateType.MILITARY_POLICE, "123"))
        assertEquals("12345", storedPlateNumber(PlateType.ENGINEERING, "12345"))
        assertEquals("יש להזין 3 עד 8 ספרות.", plateInputError(PlateType.MILITARY, "12"))
    }

    @Test
    fun embassyTakesLettersAndNeedsADigit() {
        assertEquals("CD1234521", cleanPlateInput(PlateType.EMBASSY, "cd-12345 21"))
        assertEquals(EMBASSY_DIGIT_ERROR, plateInputError(PlateType.EMBASSY, "CD"))
        assertEquals("יש להזין עד 11 אותיות ומספרים.", plateInputError(PlateType.EMBASSY, ""))
        assertNull(plateInputError(PlateType.EMBASSY, "CD12"))
    }

    @Test
    fun theFieldNeverHoldsMoreThanTheTypeAllows() {
        assertEquals("12345678", cleanPlateInput(PlateType.YELLOW, "123456789"))
        assertEquals("12", cleanPlateInput(PlateType.POLICE, "cd12"))
    }

    @Test
    fun aMissingTypeIsReadFromTheNumber() {
        assertEquals(PlateType.MILITARY, plateTypeFrom(null, "צ-1234567"))
        assertEquals(PlateType.MILITARY_POLICE, plateTypeFrom(null, "מצ-123"))
        assertEquals(PlateType.EMBASSY, plateTypeFrom(null, "CD1234521"))
        assertEquals(PlateType.YELLOW, plateTypeFrom(null, "12-345-67"))
        assertEquals(PlateType.ENGINEERING, plateTypeFrom("engineering", "12345"))
        assertEquals(PlateType.MILITARY, plateTypeFrom("not_known_yet", "צ-123"))
    }

    @Test
    fun labelsReadLikeThePlate() {
        assertEquals("צ-1234567", plateLabel(PlateType.MILITARY, "צ-1234567"))
        assertEquals("12-345-67", plateLabel(PlateType.YELLOW, "1234567"))
        assertEquals(PlatePresentation("מצ", "123"), platePresentation(PlateType.MILITARY_POLICE, "מצ-123"))
    }

    @Test
    fun sameDigitsAreRefusedAcrossTypes() {
        val plates = listOf(TreatedPlate("12-345-67"))
        val result = commitTreatedPlate("1234567", plates, PlateType.MILITARY)
        assertEquals(CommitTreatedPlateResult.Error(TREATED_PLATE_DUPLICATE_ERROR), result)
    }

    @Test
    fun registryAnswerLandsOnlyOnAYellowPlate() {
        val military = TreatedPlate("צ-1234567", plateType = PlateType.MILITARY)
        val hit = PlateLookupHit(model = "מאזדה", color = "לבן")
        assertEquals(listOf(military), applyTreatedPlateLookup(listOf(military), "1234567", hit))
    }

    @Test
    fun aFinishedNumberLeftInTheFieldIsAddedOnComplete() {
        val settled = settleTreatedPlatePending("12345", emptyList(), PlateType.POLICE) as SettledPendingPlate.Ok
        assertEquals("מ-12345", settled.committed?.plateNumber)
        assertEquals(1, settled.plates.size)
        assertEquals(
            SettledPendingPlate.Error(TREATED_PLATE_LEFTOVER_ERROR),
            settleTreatedPlatePending("12", emptyList(), PlateType.POLICE),
        )
        assertTrue((settleTreatedPlatePending("", emptyList(), PlateType.YELLOW) as SettledPendingPlate.Ok).plates.isEmpty())
    }

    @Test
    fun savedRowsKeepTheirType() {
        val rows = listOf(TreatedPlateRowInput(plateNumber = "12345", plateType = "engineering"))
        assertEquals(PlateType.ENGINEERING, mapTreatedPlateRows(rows).single().plateType)
    }
}
