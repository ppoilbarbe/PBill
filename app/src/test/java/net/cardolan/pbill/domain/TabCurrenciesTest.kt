package net.cardolan.pbill.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class TabCurrenciesTest {

    private val gbpToEur = TabCurrencies("GBP", "EUR", BigDecimal("1.17"))

    @Test
    fun sameCurrenciesShowTheAmountOnce() {
        val eur = TabCurrencies.single("EUR")
        assertEquals(1_250L, eur.toMembers(1_250L))
        assertNull(eur.formatMembers(1_250L, Locale.FRANCE))
        assertEquals(Money.format(1_250L, "EUR", Locale.FRANCE), eur.format(1_250L, locale = Locale.FRANCE))
    }

    @Test
    fun conversionRoundsHalfUpToTheMinorUnit() {
        assertEquals(1_463L, gbpToEur.toMembers(1_250L)) // 12.50 × 1.17 = 14.625
        assertEquals(0L, gbpToEur.toMembers(0L))
        assertEquals(-1_463L, gbpToEur.toMembers(-1_250L))
        // Currencies with different numbers of decimals
        assertEquals(1_882L, TabCurrencies("EUR", "JPY", BigDecimal("162.5")).toMembers(1_158L)) // 1881.75
        assertEquals(6_800L, TabCurrencies("JPY", "EUR", BigDecimal("0.0068")).toMembers(10_000L))
    }

    @Test
    fun differentCurrenciesShowBothAmounts() {
        val locale = Locale.US
        assertEquals("€14.63", gbpToEur.formatMembers(1_250L, locale))
        assertEquals("£12.50 (€14.63)", gbpToEur.format(1_250L, locale = locale))
    }

    @Test
    fun amountsInTheParticipantsCurrencyComeFirst() {
        val locale = Locale.US
        assertEquals("€14.63" to "£12.50", gbpToEur.amounts(1_463L, inMembers = true, locale = locale))
        assertEquals("€14.63 (£12.50)", gbpToEur.format(1_463L, inMembers = true, locale = locale))
        assertEquals("€14.63" to null, TabCurrencies.single("EUR").amounts(1_463L, inMembers = true, locale = locale))
    }

    @Test
    fun conversionToThePaymentCurrency() {
        assertEquals(1_250L, gbpToEur.toPayment(1_463L)) // 14.63 / 1.17 = 12.504
        assertEquals(1_250L, gbpToEur.inPayment(1_463L, inMembers = true))
        assertEquals(1_463L, gbpToEur.inPayment(1_463L, inMembers = false))
        assertEquals(10_000L, TabCurrencies("JPY", "EUR", BigDecimal("0.0068")).toPayment(6_800L))
    }

    @Test
    fun exactMembersAmountSettlesTheSuggestedReimbursement() {
        // Rate above 1: every amount has an exact counterpart
        (1L..2_000L).forEach { assertEquals(it, gbpToEur.toPayment(gbpToEur.exactMembersAmount(it)!!)) }
        // Rate below 1: the coarser pound cannot match every euro cent
        val eurToGbp = TabCurrencies("EUR", "GBP", BigDecimal("0.85"))
        val found = (1L..2_000L).mapNotNull { amount -> eurToGbp.exactMembersAmount(amount)?.let { amount to it } }
        found.forEach { (amount, gbp) -> assertEquals(amount, eurToGbp.toPayment(gbp)) }
        assertTrue(found.size in 1 until 2_000)
    }

    @Test
    fun ratesAreParsedAndInverted() {
        assertEquals(BigDecimal("1.17"), ExchangeRate.parse("1,17"))
        assertNull(ExchangeRate.parse("0"))
        assertNull(ExchangeRate.parse("-2"))
        assertNull(ExchangeRate.parse("abc"))
        assertEquals("0.854701", ExchangeRate.toStorage(ExchangeRate.inverse(BigDecimal("1.17"))))
        assertEquals("0.5", ExchangeRate.toStorage(ExchangeRate.inverse(BigDecimal("2"))))
        assertEquals("147.059", ExchangeRate.toStorage(ExchangeRate.inverse(BigDecimal("0.0068"))))
        // The inverse of the inverse gives back what was typed
        assertEquals("0.85", ExchangeRate.toStorage(ExchangeRate.inverse(ExchangeRate.inverse(BigDecimal("0.85")))))
        assertEquals("1,17", ExchangeRate.toInput(BigDecimal("1.170"), Locale.FRANCE))
        assertEquals("100", ExchangeRate.toStorage(BigDecimal("1E+2")))
    }

    @Test
    fun absurdRatesAreRefused() {
        assertNull(ExchangeRate.parse("1250000000000000000"))
        assertNull(ExchangeRate.parse("0.0000000001"))
        assertEquals(BigDecimal("1000000000"), ExchangeRate.parse("1000000000"))
        assertEquals(BigDecimal("0.000000001"), ExchangeRate.parse("0.000000001"))
        assertEquals(BigDecimal("4500000"), ExchangeRate.parse("4500000")) // KWD → IRR
    }

    @Test
    fun conversionsWithAnAbsurdStoredRateDoNotThrow() {
        val huge = TabCurrencies("GBP", "EUR", BigDecimal("1250000000000000000"))
        assertEquals(Long.MAX_VALUE, huge.toMembers(1_250L))
        assertEquals(-Long.MAX_VALUE, huge.toMembers(-1_250L))
        huge.format(1_250L, locale = Locale.US)
        huge.exactMembersAmount(1_250L)
        assertEquals(Long.MAX_VALUE, TabCurrencies("GBP", "EUR", BigDecimal("1E-30")).toPayment(1_250L))
    }

    @Test
    fun absurdAmountsAreRefused() {
        assertEquals(Money.MAX_MINOR, Money.parse("100000000000", "EUR"))
        assertNull(Money.parse("100000000000.01", "EUR"))
    }

    @Test
    fun storedRatesAreRead() {
        assertEquals(BigDecimal("1.17"), ExchangeRate.fromStorage("1.17"))
        assertNull(ExchangeRate.fromStorage("0"))
        assertNull(ExchangeRate.fromStorage(""))
        assertNull(ExchangeRate.fromStorage("1,17"))
    }
}
