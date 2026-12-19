package app.devper.pharm.presentation.settings

import app.devper.pharm.common.ServerException
import app.devper.pharm.common.error.CommonUiStateMessage
import app.devper.pharm.domain.model.PharmacistInfo
import app.devper.pharm.domain.model.Settings
import app.devper.pharm.domain.model.StoreInfo
import app.devper.pharm.domain.observer.SettingsProvider
import app.devper.pharm.domain.param.settings.UpdateSettingsParam
import app.devper.pharm.domain.repository.FakeSettingsRepository
import app.devper.pharm.domain.repository.settings.SettingsRepository
import app.devper.pharm.ui.common.runVmTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import app.devper.pharm.presentation.settings.exception.SettingsUiStateError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsEditorViewModelTest {

    @Test
    fun form_validation_routes_to_the_first_invalid_tab() {
        val valid = SettingsFormFields(storeName = "Store")
        assertTrue(valid.valid)

        assertEquals(SettingsTab.Store, valid.copy(timezone = "Bangkok").firstInvalidTab)
        assertEquals(SettingsTab.Receipt, valid.copy(receiptPaperWidth = "59").firstInvalidTab)
        assertEquals(SettingsTab.Stock, valid.copy(stockReorderDays = "0").firstInvalidTab)
        assertEquals(SettingsTab.Stock, valid.copy(stockReorderLookahead = "181").firstInvalidTab)
        assertEquals(SettingsTab.Stock, valid.copy(stockExpiringDays = "").firstInvalidTab)
    }

    private class StubPrinter(private val result: Boolean = true) : app.devper.pharm.common.print.ReceiptPrinter {
        var printed: app.devper.pharm.common.print.ReceiptTemplate? = null
        override suspend fun print(template: app.devper.pharm.common.print.ReceiptTemplate): Boolean {
            printed = template
            return result
        }
    }

    private fun sampleTemplate() = app.devper.pharm.common.print.ReceiptTemplate(
        storeName = "Store", storeAddress = "", storePhone = "", storeTaxId = "",
        billNo = "TEST", soldAt = "-", customerName = "-", items = emptyList(),
        subtotal = 0.0, itemDiscountTotal = 0.0, cartDiscount = 0.0, total = 0.0,
        received = 0.0, change = 0.0, pharmacistName = "", footer = "",
    )

    private fun vm(
        repo: SettingsRepository,
        d: app.devper.pharm.common.AppDispatchers,
        printer: StubPrinter = StubPrinter(),
        uiPrefs: app.devper.pharm.domain.repository.FakeUiPreferencesRepository =
            app.devper.pharm.domain.repository.FakeUiPreferencesRepository(),
    ) = SettingsEditorViewModel(
        SettingsProvider(repo),
        repo,
        app.devper.pharm.domain.usecase.reports.PrintReceiptUseCase(printer, d),
        app.devper.pharm.domain.observer.UiPreferencesProvider(uiPrefs),
        uiPrefs,
    )

    @Test
    fun test_print_sends_template_to_the_printer() = runVmTest { d ->
        val printer = StubPrinter(result = true)
        val model = vm(FakeSettingsRepository(), d, printer)
        advanceUntilIdle()
        model.testPrint(sampleTemplate())
        advanceUntilIdle()
        assertEquals("TEST", printer.printed?.billNo)
        assertNull(model.state.value.errorState)
    }

    @Test
    fun test_print_failure_surfaces_error() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d, StubPrinter(result = false))
        advanceUntilIdle()
        model.testPrint(sampleTemplate())
        advanceUntilIdle()
        assertIs<app.devper.pharm.presentation.settings.exception.SettingsUiStateError.TestPrintFailed>(model.state.value.errorState)
    }

    @Test
    fun enabling_ky_skip_requires_confirmation() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        model.onKySkipAuto(true)
        assertTrue(model.state.value.confirmKySkip)
        assertFalse(model.state.value.form.kySkipAuto)
    }

    @Test
    fun cancelling_ky_skip_confirmation_keeps_it_off() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        model.onKySkipAuto(true)
        model.cancelKySkipAuto()
        assertFalse(model.state.value.confirmKySkip)
        assertFalse(model.state.value.form.kySkipAuto)
    }

    @Test
    fun confirming_ky_skip_enables_it() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        model.onKySkipAuto(true)
        model.confirmKySkipAuto()
        assertFalse(model.state.value.confirmKySkip)
        assertTrue(model.state.value.form.kySkipAuto)
    }

    @Test
    fun disabling_ky_skip_needs_no_confirmation() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        model.onKySkipAuto(true)
        model.confirmKySkipAuto()
        model.onKySkipAuto(false)
        assertFalse(model.state.value.confirmKySkip)
        assertFalse(model.state.value.form.kySkipAuto)
    }

    @Test
    fun init_finishes_loading_and_refreshes() = runVmTest { d ->
        val repo = FakeSettingsRepository()
        val model = vm(repo, d)
        advanceUntilIdle()
        assertFalse(model.state.value.loading)
        assertEquals(1, repo.refreshCallCount)
    }

    @Test
    fun select_tab_updates_tab() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        model.selectTab(SettingsTab.Stock)
        assertEquals(SettingsTab.Stock, model.state.value.tab)
    }

    @Test
    fun editing_store_name_marks_state_dirty_and_savable() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        model.onStoreName("ร้านยาทดสอบ")
        assertEquals("ร้านยาทดสอบ", model.state.value.form.storeName)
        assertTrue(model.state.value.dirty)
        assertTrue(model.state.value.canSave)
    }

    @Test
    fun the_shop_licence_is_trimmed_and_saved_with_the_store() = runVmTest { d ->
        val repo = FakeSettingsRepository()
        val model = vm(repo, d)
        advanceUntilIdle()
        model.onStoreName("ร้านยาทดสอบ")
        model.onStoreLicenseNo("  ขย. 12345/2567 ")
        model.submit()
        advanceUntilIdle()
        assertEquals("ขย. 12345/2567", repo.lastUpdate?.store?.licenseNo)
    }

    @Test
    fun submit_calls_update_and_sets_message() = runVmTest { d ->
        val repo = FakeSettingsRepository()
        val model = vm(repo, d)
        advanceUntilIdle()
        model.onStoreName("ร้านยาทดสอบ")
        model.submit()
        advanceUntilIdle()
        assertNotNull(repo.lastUpdate)
        assertIs<CommonUiStateMessage.Saved>(model.state.value.messageState)
        assertFalse(model.state.value.saving)
    }

    @Test
    fun submit_does_not_replace_invalid_stock_values_with_defaults() = runVmTest { d ->
        val repo = FakeSettingsRepository()
        val model = vm(repo, d)
        advanceUntilIdle()
        model.onStoreName("Valid Store")
        model.onStockReorderDays("")

        assertFalse(model.state.value.canSave)
        model.submit()
        advanceUntilIdle()

        assertNull(repo.lastUpdate)
    }

    @Test
    fun dismiss_message_clears_message_state() = runVmTest { d ->
        val repo = FakeSettingsRepository()
        val model = vm(repo, d)
        advanceUntilIdle()
        model.onStoreName("ร้านยาทดสอบ")
        model.submit()
        advanceUntilIdle()
        assertNotNull(model.state.value.messageState)
        model.dismissMessage()
        assertNull(model.state.value.messageState)
    }

    @Test
    fun dirty_resets_to_false_after_successful_save() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        model.onStoreName("ร้านยาทดสอบ")
        assertTrue(model.state.value.dirty)
        model.submit()
        advanceUntilIdle()
        assertFalse(model.state.value.dirty)
    }

    @Test
    fun submit_failure_sets_error_and_clears_saving() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(updateThrows = true), d)
        advanceUntilIdle()
        model.onStoreName("ร้านยาใหม่")
        model.submit()
        advanceUntilIdle()
        assertNotNull(model.state.value.errorState)
        assertFalse(model.state.value.saving)
        assertNull(model.state.value.messageState)
    }

    @Test
    fun refresh_failure_sets_load_error() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(refreshThrows = true), d)
        advanceUntilIdle()
        assertIs<SettingsUiStateError.LoadSettingsFailed>(model.state.value.errorState)
        assertFalse(model.state.value.loading)
    }

    @Test
    fun editing_multiple_fields_marks_all_dirty() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        model.onStoreAddress("123 ถ.สุขุมวิท")
        model.onStorePhone("02-123-4567")
        model.onPharmacistName("ภ.ก. สมชาย")
        assertTrue(model.state.value.dirty)
        assertEquals("123 ถ.สุขุมวิท", model.state.value.form.storeAddress)
        assertEquals("02-123-4567", model.state.value.form.storePhone)
        assertEquals("ภ.ก. สมชาย", model.state.value.form.pharmacistName)
    }
    @Test
    fun display_preferences_start_from_the_stored_values() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        assertEquals("auto", model.state.value.theme)
        assertEquals("md", model.state.value.fontSize)
        assertEquals("comfortable", model.state.value.density)
        assertEquals("th", model.state.value.locale)
    }

    @Test
    fun density_change_is_reflected_in_state() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        model.onDensityChange("compact")
        advanceUntilIdle()
        assertEquals("compact", model.state.value.density)
    }

    @Test
    fun theme_and_font_changes_are_reflected_in_state() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        model.onThemeChange("dark")
        model.onFontSizeChange("lg")
        advanceUntilIdle()
        assertEquals("dark", model.state.value.theme)
        assertEquals("lg", model.state.value.fontSize)
    }

    @Test
    fun locale_change_is_reflected_in_state_and_surfaces_applied_message() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        assertFalse(model.state.value.localeChangeApplied)

        model.onLocaleChange("en")
        advanceUntilIdle()

        assertEquals("en", model.state.value.locale)
        assertTrue(model.state.value.localeChangeApplied)
    }

    @Test
    fun locale_change_to_same_value_does_not_surface_applied_message() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        model.onLocaleChange("th")
        advanceUntilIdle()
        assertFalse(model.state.value.localeChangeApplied)
    }

    @Test
    fun the_display_tab_does_not_take_part_in_saving() = runVmTest { d ->
        val model = vm(FakeSettingsRepository(), d)
        advanceUntilIdle()
        model.selectTab(SettingsTab.Display)
        advanceUntilIdle()
        assertFalse(model.state.value.tabSaves)

        model.selectTab(SettingsTab.Store)
        advanceUntilIdle()
        assertTrue(model.state.value.tabSaves)
    }

    private class LateSettings(private val real: Settings, fetchedBefore: Boolean = false) : SettingsRepository {
        var online = false
        var lastUpdate: UpdateSettingsParam? = null
            private set
        private val state = MutableStateFlow(if (fetchedBefore) real else Settings())
        private val fetched = MutableStateFlow(fetchedBefore)
        override val settings: StateFlow<Settings> = state
        override val loaded: StateFlow<Boolean> = fetched

        override suspend fun refresh(): Settings {
            if (!online) throw ServerException("offline")
            state.value = real
            fetched.value = true
            return real
        }

        override suspend fun update(param: UpdateSettingsParam): Settings {
            lastUpdate = param
            return real
        }
    }

    private val realSettings = Settings(
        store = StoreInfo(name = "Real store"),
        pharmacist = PharmacistInfo(name = "Real pharmacist"),
    )

    @Test
    fun settings_that_never_loaded_cannot_be_saved_over_the_real_ones() = runVmTest { d ->
        val repo = LateSettings(realSettings)
        val model = vm(repo, d)
        advanceUntilIdle()

        model.onStoreName("Typed store")
        model.submit()
        advanceUntilIdle()

        assertFalse(model.state.value.canSave)
        assertNull(repo.lastUpdate)
    }

    @Test
    fun a_late_first_load_replaces_a_form_built_on_defaults() = runVmTest { d ->
        val repo = LateSettings(realSettings)
        val model = vm(repo, d)
        advanceUntilIdle()
        model.onReceiptFooter("Thank you")

        repo.online = true
        model.reload()
        advanceUntilIdle()

        assertEquals("Real store", model.state.value.form.storeName)
        assertEquals("Real pharmacist", model.state.value.form.pharmacistName)
    }

    @Test
    fun settings_fetched_at_sign_in_can_be_saved_when_the_screen_reload_fails() = runVmTest { d ->
        val repo = LateSettings(realSettings, fetchedBefore = true)
        val model = vm(repo, d)
        advanceUntilIdle()

        model.onReceiptFooter("Thank you")
        model.submit()
        advanceUntilIdle()

        assertEquals("Real pharmacist", repo.lastUpdate?.pharmacist?.name)
    }
}
