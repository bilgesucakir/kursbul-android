package com.kursbul.app.feature.search

import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.CourseCard
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** The words after the price, in the current language ("ders", "ay", "dönem", "yıl", "tek sefer"). */
data class PriceUnits(val session: String, val month: String, val term: String, val year: String, val oneTime: String)

/** What a card or the course page shows for the price. */
sealed interface PriceLine {
    /** The kurum gives no price to show ("Ücret için kurumla iletişime geçin"). */
    data object Unknown : PriceLine

    data object Free : PriceLine

    /** [now] is what to pay (the discounted price while a discount is on); [old] is the real price, shown struck through, or null. */
    data class Amount(val now: String, val old: String?) : PriceLine
}

/**
 * The decided card price (owner, 2026-12-13): whole amounts without kuruş, the period after a slash: "₺600/ders", "₺1.800/ay",
 * "₺3.600/dönem", "₺15.000/yıl" (English "₺600/lesson", "₺1,800/month"); a one-time price has no unit to put after a slash:
 * "₺500 · tek sefer". An amount with kuruş keeps two decimals ("₺1.250,50/ay").
 */
object PriceFormat {
    /** "₺1.800" / "₺1.250,50". Turkish lira gets its sign; another currency gets its code in front. */
    fun money(amount: Double, currency: String?, locale: Locale): String {
        val whole = abs(amount - amount.roundToLong()) < 0.005
        val digits = if (whole) 0 else 2
        val number = NumberFormat.getNumberInstance(locale).apply {
            isGroupingUsed = true
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }.format(if (whole) amount.roundToLong().toDouble() else amount)
        return when (currency) {
            null, "TRY" -> "₺$number"
            else -> "$currency $number"
        }
    }

    /** [amount] with its billing [period]; UNKNOWN or no period is the bare amount. */
    fun withPeriod(amount: Double, currency: String?, period: BillingPeriod?, locale: Locale, units: PriceUnits): String {
        val money = money(amount, currency, locale)
        return when (period) {
            BillingPeriod.PER_SESSION -> "$money/${units.session}"
            BillingPeriod.MONTHLY -> "$money/${units.month}"
            BillingPeriod.PER_TERM -> "$money/${units.term}"
            BillingPeriod.YEARLY -> "$money/${units.year}"
            BillingPeriod.ONE_TIME -> "$money · ${units.oneTime}"
            BillingPeriod.UNKNOWN, null -> money
        }
    }

    /** The price of a course card: free, unknown, one price, or the discounted price with the real one struck through. */
    fun line(card: CourseCard, locale: Locale, units: PriceUnits): PriceLine {
        if (card.free) return PriceLine.Free
        val real = card.priceAmount ?: return PriceLine.Unknown
        val discounted = card.discountedPriceAmount
        if (card.hasActiveDiscount && discounted != null) {
            return PriceLine.Amount(
                now = withPeriod(discounted, card.currency, card.billingPeriod, locale, units),
                old = withPeriod(real, card.currency, card.billingPeriod, locale, units),
            )
        }
        return PriceLine.Amount(now = withPeriod(real, card.currency, card.billingPeriod, locale, units), old = null)
    }
}
