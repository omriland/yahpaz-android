package com.yahpz.responder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WelcomeFilmTest {
    private val atHome = GalleryFixtures.volunteer().copy(booting = false)

    @Test
    fun opensOverAQuietFrontPage() = assertTrue(atHome.canOpenWelcomeFilm())

    @Test
    fun waitsWhileLoadingOrSignedOut() {
        assertFalse(atHome.copy(booting = true).canOpenWelcomeFilm())
        assertFalse(atHome.copy(userId = null).canOpenWelcomeFilm())
    }

    @Test
    fun neverCoversWhatThePersonCameFor() {
        assertFalse(atHome.copy(fillEventId = "e1").canOpenWelcomeFilm())
        assertFalse(atHome.copy(openEventId = "e1").canOpenWelcomeFilm())
        assertFalse(atHome.copy(trackToken = "t1").canOpenWelcomeFilm())
        assertFalse(atHome.copy(currentShift = GalleryFixtures.currentShift()).canOpenWelcomeFilm())
    }

    @Test
    fun givesWayToThePagesThatMustComeFirst() {
        assertFalse(atHome.copy(mustChangePassword = true).canOpenWelcomeFilm())
        assertFalse(atHome.copy(personalVehiclePromptOpen = true).canOpenWelcomeFilm())
        assertFalse(atHome.copy(sessionOffline = true).canOpenWelcomeFilm())
    }
}
