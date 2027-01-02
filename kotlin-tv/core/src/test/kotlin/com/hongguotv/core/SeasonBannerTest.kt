// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonBannerTest {
    private fun offer(
        seasonAutoplay: Boolean = true,
        autoNext: Boolean = true,
        suppressed: Boolean = false,
        pending: Boolean = false,
        foreground: Boolean = true,
        alreadyResolved: Boolean = false,
        bannerShowing: Boolean = false,
    ) = SeasonBanner.shouldOffer(
        seasonAutoplay, autoNext, suppressed, pending, foreground,
        alreadyResolved, bannerShowing,
    )

    @Test
    fun offersOnceWhenEligible() {
        assertTrue(offer())
        assertEquals(10_000L, SeasonBanner.SHOW_MILLIS)
    }

    @Test
    fun neverStacksBanners() {
        // Regression: tick re-offered every second, orphan banners stayed
        // on screen after switching to the next season.
        assertFalse(offer(alreadyResolved = true))
        assertFalse(offer(bannerShowing = true))
        assertFalse(offer(pending = true))
    }

    @Test
    fun respectsUserSwitches() {
        assertFalse(offer(seasonAutoplay = false))
        assertFalse(offer(autoNext = false))
        assertFalse(offer(suppressed = true))
        assertFalse(offer(foreground = false))
    }
}
