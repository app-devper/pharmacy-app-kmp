package app.devper.pharm.domain.extension

import app.devper.pharm.common.value.Money
import app.devper.pharm.common.value.Quantity

import app.devper.pharm.domain.model.SaleItemSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals

class SaleItemExtTest {

    private fun snap(qty: Int, returned: Int = 0, factor: Int = 1) = SaleItemSnapshot(
        id = "s1", drugId = "d1", drugName = "x", qty = qty,
        price = Money(1.0), originalPrice = Money(1.0), itemDiscount = Money(0.0),
        unit = "ชิ้น", unitFactor = factor, priceTier = "retail",
        returnedQty = returned,
    )

    @Test
    fun base_unit_passes_through() {
        assertEquals(3, snap(qty = 10).resolveReturnQty(displayQty = 3))
    }

    @Test
    fun alt_unit_multiplies_by_factor() {

        val item = snap(qty = 100, factor = 10)
        assertEquals(20, item.resolveReturnQty(displayQty = 2))
    }

    @Test
    fun coerced_to_zero_for_negative_input() {
        assertEquals(0, snap(qty = 10).resolveReturnQty(displayQty = -5))
    }

    @Test
    fun coerced_to_remaining_when_above_max() {

        assertEquals(3, snap(qty = 10, returned = 7).resolveReturnQty(displayQty = 99))
    }

    @Test
    fun factor_one_treated_as_base_unit() {

        assertEquals(2, snap(qty = 5, factor = 1).resolveReturnQty(displayQty = 2))
    }

    @Test
    fun factor_zero_or_negative_treated_as_base() {

        assertEquals(2, snap(qty = 5, factor = 0).resolveReturnQty(displayQty = 2))
    }

    private fun sale(total: Double, discount: Double) = app.devper.pharm.domain.model.SaleSummary(
        id = "sale", billNo = "B1", customerName = "", total = Money(total), discount = Money(discount),
        soldAt = null, voided = false,
    )

    private fun priced(price: Double, qty: Int, returned: Int = 0) = snap(qty = qty, returned = returned).copy(price = Money(price))

    @Test
    fun refund_pays_the_share_of_the_bill_paid_after_its_discount() {
        assertEquals(Money(90.0), priced(price = 100.0, qty = 1).refundFor(baseQty = 1, sale = sale(total = 900.0, discount = 100.0)))
    }

    @Test
    fun refund_is_settled_against_units_returned_before() {
        val item = priced(price = 10.0, qty = 3, returned = 1)
        assertEquals(Money(9.5), item.refundFor(baseQty = 1, sale = sale(total = 95.0, discount = 5.0)))
    }

    @Test
    fun refund_without_a_bill_discount_is_the_price() {
        assertEquals(Money(30.0), priced(price = 10.0, qty = 3).refundFor(baseQty = 3, sale = sale(total = 30.0, discount = 0.0)))
    }
}
