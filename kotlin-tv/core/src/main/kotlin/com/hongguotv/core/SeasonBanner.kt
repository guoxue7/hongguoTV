// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.core

/**
 * safe15: next-season banner offer policy. The player tick calls the
 * prepare step every second; offering again while a next season is
 * already resolved or a banner is already showing stacked orphan
 * banners that were never removed after switching seasons.
 */
object SeasonBanner {
    const val SHOW_MILLIS = 10_000L

    fun shouldOffer(
        seasonAutoplay: Boolean,
        autoNext: Boolean,
        suppressed: Boolean,
        pending: Boolean,
        foreground: Boolean,
        alreadyResolved: Boolean,
        bannerShowing: Boolean,
    ): Boolean = seasonAutoplay && autoNext && !suppressed && !pending &&
        foreground && !alreadyResolved && !bannerShowing
}
