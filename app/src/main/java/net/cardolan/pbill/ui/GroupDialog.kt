package net.cardolan.pbill.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.cardolan.pbill.R
import net.cardolan.pbill.domain.ExchangeRate
import net.cardolan.pbill.domain.Money
import net.cardolan.pbill.domain.TabCurrencies

/**
 * Name and currencies of a tab, to create one or to edit an existing one: the currency of the
 * payments, in which amounts are entered and stored, and the currency of the participants'
 * money with its exchange rate. The rate is entered both ways (1 GBP = x EUR, 1 EUR = y GBP):
 * changing one value updates the other.
 *
 * When editing ([hasAmounts] tells whether the tab holds amounts), changing the payment
 * currency shows that amounts are not converted, and that they get rounded when the new
 * currency has fewer decimals. When it holds reimbursements in the participants' currency
 * ([hasConvertedTransfers]), changing the rate shows that their value, so the balances, change.
 */
@Composable
fun GroupDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    initialCurrencies: TabCurrencies,
    onDismiss: () -> Unit,
    onConfirm: (name: String, currencies: TabCurrencies) -> Unit,
    hasAmounts: Boolean = false,
    hasConvertedTransfers: Boolean = false,
) {
    val initialRate = remember { ExchangeRate.toInput(initialCurrencies.rate) }
    val initialInverse = remember { ExchangeRate.toInput(ExchangeRate.inverse(initialCurrencies.rate)) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    var currency by rememberSaveable { mutableStateOf(initialCurrencies.payment) }
    var memberCurrency by rememberSaveable { mutableStateOf(initialCurrencies.members) }
    var rateText by rememberSaveable { mutableStateOf(initialRate) }
    var inverseText by rememberSaveable { mutableStateOf(initialInverse) }
    val single = currency == memberCurrency
    val rate = ExchangeRate.parse(rateText)
    val initialCurrency = initialCurrencies.payment
    val currencyChanged = hasAmounts && currency != initialCurrency
    val rounded = currencyChanged && Money.fractionDigits(currency) < Money.fractionDigits(initialCurrency)
    val rateChanged = if (single || initialCurrencies.isSingle) {
        single != initialCurrencies.isSingle
    } else {
        rate != null && rate.compareTo(initialCurrencies.rate) != 0
    }
    val modified = name != initialName || currency != initialCurrency ||
        memberCurrency != initialCurrencies.members || (!single && rateText != initialRate)
    var confirmDiscard by remember { mutableStateOf(false) }

    if (confirmDiscard) {
        DiscardChangesDialog(onDiscard = onDismiss, onKeepEditing = { confirmDiscard = false })
    }

    AlertDialog(
        // Tapping outside or going back keeps unsaved input unless confirmed; Cancel discards it
        onDismissRequest = { if (modified) confirmDiscard = true else onDismiss() },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.group_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                CurrencyDropdown(
                    label = stringResource(R.string.group_payment_currency),
                    selectedCode = currency,
                    onSelect = { currency = it },
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (currencyChanged) {
                    Text(
                        stringResource(R.string.group_currency_not_converted) +
                            if (rounded) " " + stringResource(R.string.group_currency_rounded) else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (rounded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                CurrencyDropdown(
                    label = stringResource(R.string.group_member_currency),
                    selectedCode = memberCurrency,
                    onSelect = { memberCurrency = it },
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    stringResource(R.string.group_member_currency_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (!single) {
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { text ->
                            rateText = text
                            ExchangeRate.parse(text)?.let { inverseText = ExchangeRate.toInput(ExchangeRate.inverse(it)) }
                        },
                        label = { Text(stringResource(R.string.group_exchange_rate)) },
                        prefix = { Text("1 $currency = ") },
                        suffix = { Text(memberCurrency) },
                        isError = rate == null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    OutlinedTextField(
                        value = inverseText,
                        onValueChange = { text ->
                            inverseText = text
                            ExchangeRate.parse(text)?.let { rateText = ExchangeRate.toInput(ExchangeRate.inverse(it)) }
                        },
                        prefix = { Text("1 $memberCurrency = ") },
                        suffix = { Text(currency) },
                        isError = ExchangeRate.parse(inverseText) == null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        stringResource(R.string.group_exchange_rate_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (hasConvertedTransfers && rateChanged) {
                    Text(
                        stringResource(R.string.group_rate_changes_balances),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val currencies = if (single) TabCurrencies.single(currency) else TabCurrencies(currency, memberCurrency, rate!!)
                    onConfirm(name.trim(), currencies)
                },
                enabled = name.isNotBlank() && (single || (rate != null && ExchangeRate.parse(inverseText) != null)),
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
