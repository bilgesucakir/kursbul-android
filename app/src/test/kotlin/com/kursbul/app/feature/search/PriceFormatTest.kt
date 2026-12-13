package com.kursbul.app.feature.search

import com.kursbul.app.testing.card
import com.kursbul.core.model.BillingPeriod
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class PriceFormatTest {
    private val tr = Locale.forLanguageTag("tr-TR")
    private val en = Locale.forLanguageTag("en-GB")
    private val trUnits = PriceUnits(session = "ders", month = "ay", term = "dönem", year = "yıl", oneTime = "tek sefer")
    private val enUnits = PriceUnits(session = "lesson", month = "month", term = "term", year = "year", oneTime = "one time")

    private fun text(amount: Double, period: BillingPeriod?, locale: Locale = tr, units: PriceUnits = trUnits, currency: String? = "TRY") =
        PriceFormat.withPeriod(amount, currency, period, locale, units)

    @Test
    fun theDecidedTurkishFormats() {
        assertEquals("₺600/ders", text(600.0, BillingPeriod.PER_SESSION))
        assertEquals("₺1.800/ay", text(1800.0, BillingPeriod.MONTHLY))
        assertEquals("₺3.600/dönem", text(3600.0, BillingPeriod.PER_TERM))
        assertEquals("₺15.000/yıl", text(15000.0, BillingPeriod.YEARLY))
    }

    @Test
    fun aOneTimePriceHasNoSlash() {
        assertEquals("₺500 · tek sefer", text(500.0, BillingPeriod.ONE_TIME))
        assertEquals("₺500 · one time", text(500.0, BillingPeriod.ONE_TIME, en, enUnits))
    }

    @Test
    fun englishUsesItsOwnNumberFormatAndWords() {
        assertEquals("₺600/lesson", text(600.0, BillingPeriod.PER_SESSION, en, enUnits))
        assertEquals("₺1,800/month", text(1800.0, BillingPeriod.MONTHLY, en, enUnits))
        assertEquals("₺3,600/term", text(3600.0, BillingPeriod.PER_TERM, en, enUnits))
        assertEquals("₺15,000/year", text(15000.0, BillingPeriod.YEARLY, en, enUnits))
    }

    @Test
    fun wholeAmountsHaveNoKurusAndOthersKeepTwoDecimals() {
        assertEquals("₺600", PriceFormat.money(600.0, "TRY", tr))
        assertEquals("₺600", PriceFormat.money(600.00, "TRY", tr))
        assertEquals("₺1.250,50", PriceFormat.money(1250.5, "TRY", tr))
        assertEquals("₺99,99", PriceFormat.money(99.99, "TRY", tr))
        assertEquals("₺1,250.50", PriceFormat.money(1250.5, "TRY", en))
    }

    @Test
    fun aMissingPeriodOrCurrencyIsStillAPrice() {
        assertEquals("₺250", text(250.0, null))
        assertEquals("₺250", text(250.0, BillingPeriod.UNKNOWN))
        assertEquals("₺250/ay", text(250.0, BillingPeriod.MONTHLY, currency = null))
        assertEquals("EUR 250/ay", text(250.0, BillingPeriod.MONTHLY, currency = "EUR"))
    }

    @Test
    fun aFreeCourseIsFreeWhateverThePriceField() {
        val c = card("a").copy(free = true, priceAmount = 100.0, billingPeriod = BillingPeriod.MONTHLY)
        assertEquals(PriceLine.Free, PriceFormat.line(c, tr, trUnits))
    }

    @Test
    fun noPriceIsUnknown() {
        assertEquals(PriceLine.Unknown, PriceFormat.line(card("a"), tr, trUnits))
    }

    @Test
    fun anActiveDiscountShowsTheDiscountedPriceAndTheOldOne() {
        val c = card("a").copy(
            priceAmount = 1800.0, billingPeriod = BillingPeriod.MONTHLY, currency = "TRY",
            hasActiveDiscount = true, discountedPriceAmount = 1620.0,
        )
        assertEquals(PriceLine.Amount(now = "₺1.620/ay", old = "₺1.800/ay"), PriceFormat.line(c, tr, trUnits))
    }

    @Test
    fun anEndedDiscountIsIgnored() {
        val c = card("a").copy(priceAmount = 1800.0, billingPeriod = BillingPeriod.MONTHLY, hasActiveDiscount = false, discountedPriceAmount = 1620.0)
        assertEquals(PriceLine.Amount(now = "₺1.800/ay", old = null), PriceFormat.line(c, tr, trUnits))
    }
}
