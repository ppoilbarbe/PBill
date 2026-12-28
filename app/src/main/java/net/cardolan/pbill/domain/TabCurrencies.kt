package net.cardolan.pbill.domain

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Currencies of a tab: [payment] is the currency of the expenses, in which every amount is
 * stored; [members] is the currency of the participants' money, used to show the converted
 * amounts. [rate] is the value of 1 [payment] unit in [members] units.
 */
data class TabCurrencies(val payment: String, val members: String, val rate: BigDecimal = BigDecimal.ONE) {

    /** Both currencies are the same: amounts are shown once, without conversion. */
    val isSingle: Boolean get() = payment == members

    /** Stored amount (minor unit of [payment]) converted to the minor unit of [members], rounded half up. */
    fun toMembers(minor: Long): Long {
        if (isSingle) return minor
        return BigDecimal.valueOf(minor, Money.fractionDigits(payment))
            .multiply(rate)
            .setScale(Money.fractionDigits(members), RoundingMode.HALF_UP)
            .unscaledValue()
            .toLongSaturated()
    }

    /** Amount in [members] (minor unit) converted to the minor unit of [payment], rounded half up. */
    fun toPayment(memberMinor: Long): Long {
        if (isSingle) return memberMinor
        return BigDecimal.valueOf(memberMinor, Money.fractionDigits(members))
            .divide(rate, Money.fractionDigits(payment), RoundingMode.HALF_UP)
            .unscaledValue()
            .toLongSaturated()
    }

    /** Stored amount, in [members] when [inMembers], else in [payment], as an amount in [payment]. */
    fun inPayment(minor: Long, inMembers: Boolean): Long = if (inMembers) toPayment(minor) else minor

    /**
     * Amount in [members] worth exactly [paymentMinor] once converted back, so that recording a
     * suggested reimbursement in the participants' currency settles it; null when the minor unit
     * of [members] is too coarse for this amount.
     */
    fun exactMembersAmount(paymentMinor: Long): Long? {
        val guess = toMembers(paymentMinor)
        return (-2L..2L).map { guess + it }.firstOrNull { toPayment(it) == paymentMinor }
    }

    /** Currency of a stored amount. */
    fun code(inMembers: Boolean): String = if (inMembers) members else payment

    /**
     * A stored amount formatted in its own currency, and converted to the other currency (null
     * when both currencies are the same).
     */
    fun amounts(minor: Long, inMembers: Boolean = false, locale: Locale = Locale.getDefault()): Pair<String, String?> {
        val own = Money.format(minor, code(inMembers), locale)
        if (isSingle) return own to null
        val other = if (inMembers) Money.format(toPayment(minor), payment, locale) else Money.format(toMembers(minor), members, locale)
        return own to other
    }

    /** The amount in [payment]. */
    fun formatPayment(minor: Long, locale: Locale = Locale.getDefault()): String = Money.format(minor, payment, locale)

    /** The converted amount in [members]; null when both currencies are the same. */
    fun formatMembers(minor: Long, locale: Locale = Locale.getDefault()): String? =
        if (isSingle) null else Money.format(toMembers(minor), members, locale)

    /**
     * "£12.50 (€14.63)", or just "€12.50" when both currencies are the same; an amount in
     * [members] ([inMembers]) comes first: "€14.63 (£12.50)".
     */
    fun format(minor: Long, inMembers: Boolean = false, locale: Locale = Locale.getDefault()): String {
        val (own, other) = amounts(minor, inMembers, locale)
        return if (other == null) own else "$own ($other)"
    }

    companion object {
        /** Currencies of a tab whose participants pay in the same currency as the expenses. */
        fun single(code: String) = TabCurrencies(code, code)
    }
}

/**
 * Conversions must never throw, or the tab could no longer be opened: an amount too large for a
 * Long (absurd rate stored by an older version or imported) becomes the largest one.
 */
private fun BigInteger.toLongSaturated(): Long = when {
    bitLength() < Long.SIZE_BITS -> toLong()
    signum() < 0 -> -Long.MAX_VALUE
    else -> Long.MAX_VALUE
}

/** Exchange rates, as entered by the user and as stored (plain decimal text, "1.17"). */
object ExchangeRate {
    /** Significant digits kept when a rate is computed as the inverse of the other. */
    private val PRECISION = MathContext(6, RoundingMode.HALF_UP)

    /** Largest rate accepted, far above any real one; the smallest is its inverse. */
    private val MAX = BigDecimal("1000000000")
    private val MIN = BigDecimal("0.000000001")

    /** Parses a user-entered rate ("1.17", "1,17"); null unless between [MIN] and [MAX]. */
    fun parse(text: String): BigDecimal? = Numbers.parseDecimal(text)?.takeIf { it in MIN..MAX }

    /** Reads a stored rate; null when invalid. */
    fun fromStorage(text: String): BigDecimal? = text.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }

    fun toStorage(rate: BigDecimal): String = rate.stripTrailingZeros().toPlainString()

    /** Rate of the opposite direction (1 EUR in GBP from 1 GBP in EUR), to six significant digits. */
    fun inverse(rate: BigDecimal): BigDecimal = BigDecimal.ONE.divide(rate, PRECISION).stripTrailingZeros()

    /** Plain editable representation of a rate ("1,17" in French). */
    fun toInput(rate: BigDecimal, locale: Locale = Locale.getDefault()): String =
        rate.stripTrailingZeros().toPlainString().replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)
}
