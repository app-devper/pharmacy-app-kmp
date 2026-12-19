package app.devper.pharm.domain.extension

import app.devper.pharm.common.value.Money
import app.devper.pharm.domain.model.SaleItemSnapshot
import app.devper.pharm.domain.model.SaleSummary

fun SaleItemSnapshot.resolveReturnQty(displayQty: Int): Int {
    val factor = if (unitFactor > 1) unitFactor else 1
    return (displayQty * factor).coerceIn(0, remainingQty)
}

fun SaleItemSnapshot.refundFor(baseQty: Int, sale: SaleSummary): Money {
    val share = sale.paidShare()
    val after = (price * (returnedQty + baseQty) * share).roundToSatang()
    val before = (price * returnedQty * share).roundToSatang()
    return (after - before).roundToSatang()
}

private fun SaleSummary.paidShare(): Double {
    val gross = total + discount
    return if (gross.isPositive) total.amount / gross.amount else 1.0
}
