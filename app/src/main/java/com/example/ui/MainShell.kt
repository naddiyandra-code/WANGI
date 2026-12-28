package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.FinanceCalculator
import com.example.data.FinanceData
import com.example.data.UiPrefs
import com.example.data.UiState
import com.example.data.WangiStrings
import com.example.ui.components.DatePickerField
import com.example.ui.components.wangiFieldColors
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LegalDocScreen
import com.example.ui.screens.LiabilitiesScreen
import com.example.ui.screens.ReceivablesScreen
import com.example.ui.screens.SavingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TransactionFormSheet
import com.example.ui.screens.TransactionsScreen
import com.example.ui.screens.WalletsScreen
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.WangiTheme

private data class NavTabItem(
    val tab: MainTab,
    val labelId: String,
    val labelEn: String,
    val icon: ImageVector,
)

private val PRIMARY_TABS = listOf(
    NavTabItem(MainTab.HOME, "Home", "Home", Icons.Rounded.Dashboard),
    NavTabItem(MainTab.WALLETS, "Dompet", "Wallets", Icons.Rounded.AccountBalanceWallet),
    NavTabItem(MainTab.TRANSACTIONS, "Catat", "Log", Icons.AutoMirrored.Rounded.ReceiptLong),
    NavTabItem(MainTab.LIABILITIES, "Tagihan", "Bills", Icons.Rounded.EventNote),
    NavTabItem(MainTab.SAVINGS, "Nabung", "Save", Icons.Rounded.Savings),
    NavTabItem(MainTab.RECEIVABLES, "Piutang", "Owed", Icons.Rounded.Handshake),
)

@Composable
fun MainShell(
    vm: WangiViewModel,
    userEmail: String,
    prefs: UiPrefs,
    onToggleLang: () -> Unit,
    onToggleHideBalance: () -> Unit,
    onCycleTheme: () -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetAutoLogoutMinutes: (Int) -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val colors = WangiTheme.colors
    val s = remember(prefs.lang) { WangiStrings(prefs.lang) }

    val uiState by vm.financeState.collectAsState()
    val from by vm.periodFrom.collectAsState()
    val to by vm.periodTo.collectAsState()
    val activeTab by vm.activeTab.collectAsState()
    val txFilter by vm.txFilter.collectAsState()
    val obFilter by vm.obFilter.collectAsState()
    val selectedDay by vm.selectedDay.collectAsState()
    val snackbarMsg by vm.snackbar.collectAsState()
    val showTxSheet by vm.showNewTxSheet.collectAsState()
    val editingTx by vm.openTxSheet.collectAsState()
    val prefillInstallment by vm.prefillInstallment.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var periodExpanded by remember { mutableStateOf(false) }
    var isScrolling by remember { mutableStateOf(false) }

    LaunchedEffect(snackbarMsg?.id) {
        val msg = snackbarMsg ?: return@LaunchedEffect
        val actionLabel = if (msg.undoAction != null) s.t("Batalin", "Undo") else null
        val result = snackbarHostState.showSnackbar(
            message = msg.text,
            actionLabel = actionLabel,
            duration = if (actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) {
            vm.triggerUndo(msg)
        } else {
            vm.consumeSnackbar()
        }
    }

    val isPrimaryTab = activeTab in PRIMARY_TABS.map { it.tab }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            containerColor = colors.bg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = isPrimaryTab && uiState is UiState.Success && !isScrolling,
                    enter = scaleIn(),
                    exit = scaleOut(),
                ) {
                    FloatingActionButton(
                        onClick = { vm.openNewTransaction() },
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                        modifier = Modifier.testTag("fab_add_tx"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = s.t("Catat transaksi", "Add transaction"))
                    }
                }
            },
            bottomBar = {
                if (!useRail && isPrimaryTab) {
                    NavigationBar(
                        containerColor = colors.card,
                        tonalElevation = 0.dp,
                    ) {
                        PRIMARY_TABS.forEach { item ->
                            NavigationBarItem(
                                selected = activeTab == item.tab,
                                onClick = { vm.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = if (s.isEn) item.labelEn else item.labelId,
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (s.isEn) item.labelEn else item.labelId,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = colors.accent,
                                    selectedTextColor = colors.accent,
                                    indicatorColor = colors.accent.copy(alpha = 0.14f),
                                    unselectedIconColor = colors.muted,
                                    unselectedTextColor = colors.muted,
                                ),
                                modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail && isPrimaryTab) {
                    NavigationRail(
                        containerColor = colors.card,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        PRIMARY_TABS.forEach { item ->
                            NavigationRailItem(
                                selected = activeTab == item.tab,
                                onClick = { vm.selectTab(item.tab) },
                                icon = { Icon(item.icon, contentDescription = if (s.isEn) item.labelEn else item.labelId) },
                                label = { Text(if (s.isEn) item.labelEn else item.labelId, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = colors.accent,
                                    selectedTextColor = colors.accent,
                                    indicatorColor = colors.accent.copy(alpha = 0.14f),
                                    unselectedIconColor = colors.muted,
                                    unselectedTextColor = colors.muted,
                                ),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Persistent WangI Header
                    WangiTopBar(
                        prefs = prefs,
                        s = s,
                        onToggleLang = onToggleLang,
                        onToggleHideBalance = onToggleHideBalance,
                        onCycleTheme = onCycleTheme,
                        onOpenSettings = { vm.selectTab(MainTab.SETTINGS) },
                    )

                    when (val state = uiState) {
                        is UiState.Loading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = colors.accent)
                            }
                        }

                        is UiState.Error -> {
                            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(s.t("Duh, data belum ke-load", "Oops, couldn't load data"), style = MaterialTheme.typography.titleLarge, color = colors.expense)
                                    Text(state.message, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                                }
                            }
                        }

                        is UiState.Success -> {
                            val data = state.data
                            val cycleStartDay = data.settings.pd.toInt().coerceIn(1, 31)

                            if (isPrimaryTab) {
                                PeriodBar(
                                    from = from,
                                    to = to,
                                    cycleStartDay = cycleStartDay,
                                    expanded = periodExpanded,
                                    s = s,
                                    onToggleExpanded = { periodExpanded = !periodExpanded },
                                    onPrev = { vm.shiftPeriod(-1, cycleStartDay) },
                                    onNext = { vm.shiftPeriod(1, cycleStartDay) },
                                    onSetRange = { f, t -> vm.setPeriod(f, t) },
                                    onApplyPreset = { vm.applyPreset(it, cycleStartDay) },
                                    onSetCycleStart = { vm.updateCycleStartDay(it) },
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .widthIn(max = 760.dp),
                            ) {
                                MainTabContent(
                                    activeTab = activeTab,
                                    data = data,
                                    userEmail = userEmail,
                                    from = from,
                                    to = to,
                                    selectedDay = selectedDay,
                                    txFilter = txFilter,
                                    obFilter = obFilter,
                                    prefillInstallment = prefillInstallment,
                                    hideBalance = prefs.hideBalance,
                                    biometricEnabled = prefs.biometricEnabled,
                                    autoLogoutMinutes = prefs.autoLogoutMinutes,
                                    s = s,
                                    vm = vm,
                                    onSetBiometricEnabled = onSetBiometricEnabled,
                                    onSetAutoLogoutMinutes = onSetAutoLogoutMinutes,
                                    onSignOut = {
                                        onSignOut()
                                        signOutUser(credentialManager, scope)
                                    },
                                    onScrollChanged = { isScrolling = it },
                                )
                            }

                            if (showTxSheet) {
                                TransactionFormSheet(
                                    existing = editingTx,
                                    data = data,
                                    s = s,
                                    onDismiss = { vm.dismissTxSheet() },
                                    onSave = { id, d, h, t, c, a, n, via, ac ->
                                        vm.saveTransaction(id, d, h, t, c, a, n, via, ac)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WangiTopBar(
    prefs: UiPrefs,
    s: WangiStrings,
    onToggleLang: () -> Unit,
    onToggleHideBalance: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = WangiTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.card,
        border = BorderStroke(0.dp, colors.border),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(
                        painter = painterResource(R.drawable.wangi_header_logo),
                        contentDescription = "WangI",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(38.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onToggleLang,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("lang_toggle_button"),
                    ) {
                        Text(
                            text = if (s.isEn) "ID" else "EN",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent,
                        )
                    }
                    IconButton(onClick = onToggleHideBalance, modifier = Modifier.testTag("hide_balance_button")) {
                        Icon(
                            imageVector = if (prefs.hideBalance) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = s.t("Sembunyikan saldo", "Toggle balance visibility"),
                            tint = colors.text,
                        )
                    }
                    IconButton(onClick = onCycleTheme, modifier = Modifier.testTag("theme_toggle_button")) {
                        val icon = when (prefs.themeMode) {
                            ThemeMode.AUTO -> Icons.Rounded.BrightnessAuto
                            ThemeMode.LIGHT -> Icons.Rounded.LightMode
                            ThemeMode.DARK -> Icons.Rounded.DarkMode
                        }
                        Icon(icon, contentDescription = s.t("Ubah tema", "Change theme"), tint = colors.text)
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("settings_button")) {
                        Icon(Icons.Rounded.Settings, contentDescription = s.t("Pengaturan", "Settings"), tint = colors.text)
                    }
                }
            }
            HorizontalDivider(color = colors.border)
        }
    }
}

@Composable
private fun PeriodBar(
    from: String,
    to: String,
    cycleStartDay: Int,
    expanded: Boolean,
    s: WangiStrings,
    onToggleExpanded: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSetRange: (String, String) -> Unit,
    onApplyPreset: (String) -> Unit,
    onSetCycleStart: (Int) -> Unit,
) {
    val colors = WangiTheme.colors
    var startDayInput by remember(cycleStartDay) { mutableStateOf(cycleStartDay.toString()) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.card,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onPrev, modifier = Modifier.testTag("period_prev_button")) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = s.t("Periode sebelumnya", "Previous period"), tint = colors.text)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onToggleExpanded() }
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${FinanceCalculator.formatDateShort(from, s.lang)} – ${FinanceCalculator.formatDateShort(to, s.lang)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.testTag("period_next_button")) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = s.t("Periode berikutnya", "Next period"), tint = colors.text)
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = false, onClick = { onApplyPreset("cur") }, label = { Text(s.t("Bulan ini", "This cycle")) })
                        FilterChip(selected = false, onClick = { onApplyPreset("prev") }, label = { Text(s.t("Bulan lalu", "Last cycle")) })
                        FilterChip(selected = false, onClick = { onApplyPreset("30d") }, label = { Text(s.t("30 hari", "30 days")) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DatePickerField(s.t("Mulai", "From"), from, { onSetRange(it, if (it > to) it else to) }, Modifier.weight(1f))
                        DatePickerField(s.t("Sampai", "To"), to, { onSetRange(if (it < from) it else from, it) }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = startDayInput,
                            onValueChange = { startDayInput = it.filter(Char::isDigit).take(2) },
                            label = { Text(s.t("Tanggal gajian / mulai (1–31)", "Payday / start day (1–31)")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = wangiFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                val d = (startDayInput.toIntOrNull() ?: 1).coerceIn(1, 31)
                                onSetCycleStart(d)
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(s.t("Simpan", "Save"), color = colors.accent, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
            HorizontalDivider(color = colors.border)
        }
    }
}

@Composable
private fun MainTabContent(
    activeTab: MainTab,
    data: FinanceData,
    userEmail: String,
    from: String,
    to: String,
    selectedDay: Int?,
    txFilter: TxFilter,
    obFilter: LiabilityFilter,
    prefillInstallment: Pair<Long, Int>?,
    hideBalance: Boolean,
    biometricEnabled: Boolean,
    autoLogoutMinutes: Int,
    s: WangiStrings,
    vm: WangiViewModel,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetAutoLogoutMinutes: (Int) -> Unit,
    onSignOut: () -> Unit,
    onScrollChanged: (Boolean) -> Unit,
) {
    when (activeTab) {
        MainTab.HOME -> HomeScreen(
            data = data,
            from = from,
            to = to,
            selectedDay = selectedDay,
            hideBalance = hideBalance,
            s = s,
            onSelectDay = vm::setSelectedDay,
            onJumpToDay = vm::jumpToTransactionsDay,
            onDedupeLiabilities = { vm.dedupeLiabilities(data) },
            onAdjustPrevBalance = { acc, bal -> vm.adjustPreviousPeriodBalance(data, acc, bal) },
            onUpdateAllocPcts = vm::updateAllocPcts,
            onSaveBudget = vm::saveBudget,
            onDeleteBudget = vm::deleteBudget,
            onOpenSettings = { vm.selectTab(MainTab.SETTINGS) },
            onScrollChanged = onScrollChanged,
        )

        MainTab.WALLETS -> WalletsScreen(
            data = data,
            from = from,
            to = to,
            hideBalance = hideBalance,
            s = s,
            onSaveAccount = vm::saveAccount,
            onDeleteAccount = vm::deleteAccount,
            onAdjustAccount = vm::adjustAccountBalance,
            onDeleteAdjustment = vm::deleteAdjustment,
            onClearLegacyAdj = vm::clearLegacyAdj,
            onMarkChecked = vm::markAccountChecked,
            onSaveTransfer = vm::saveTransfer,
            onDeleteTransfer = vm::deleteTransfer,
            onScrollChanged = onScrollChanged,
        )

        MainTab.TRANSACTIONS -> TransactionsScreen(
            data = data,
            from = from,
            to = to,
            filter = txFilter,
            hideBalance = hideBalance,
            s = s,
            onFilterChange = vm::updateTxFilter,
            onQuickAdd = vm::quickLogTransaction,
            onEditTx = vm::openEditTransaction,
            onDeleteTx = { vm.deleteTransaction(it, data) },
            onAssignAccount = vm::assignAccount,
            onAssignAllUnassigned = { vm.assignAccountToAll(data, it) },
            onAutoMatchByVia = { vm.autoMatchAccountsByVia(data) },
            onDeleteAllManual = { vm.deleteManualTransactions(data) },
            onSaveRecurring = { id, t, n, a, d, st, c, via, ac -> vm.saveRecurring(id, t, n, a, d, st, c, via, ac, data) },
            onDeleteRecurring = vm::deleteRecurring,
            onScrollChanged = onScrollChanged,
        )

        MainTab.LIABILITIES -> LiabilitiesScreen(
            data = data,
            from = from,
            to = to,
            filter = obFilter,
            prefillInstallment = prefillInstallment,
            hideBalance = hideBalance,
            s = s,
            onConsumePrefill = vm::consumePrefillInstallment,
            onUseCalculatorResult = vm::useInstallmentCalculatorResult,
            onFilterChange = vm::updateObFilter,
            onSaveLiability = vm::saveLiability,
            onDeleteLiability = { vm.deleteLiability(it, data) },
            onDeleteAllLiabilities = { vm.deleteAllLiabilities(data) },
            onPayLiability = vm::payLiability,
            onUnpayLiability = vm::unpayLiability,
            onUpdateRecordField = vm::updateLiabilityRecordField,
            onUpdatePaidTxDate = vm::updatePaidTxDate,
            onDedupeLiabilities = { vm.dedupeLiabilities(data) },
            onShowMessage = { vm.showMessage(it) },
            onScrollChanged = onScrollChanged,
        )

        MainTab.SAVINGS -> SavingsScreen(
            data = data,
            from = from,
            to = to,
            hideBalance = hideBalance,
            s = s,
            onSaveGoal = vm::saveSavingsGoal,
            onDeleteGoal = { vm.deleteSavingsGoal(it, data) },
            onDeleteAllSavings = { vm.deleteAllSavings(data) },
            onMoveSavings = vm::moveSavings,
            onScrollChanged = onScrollChanged,
        )

        MainTab.RECEIVABLES -> ReceivablesScreen(
            data = data,
            hideBalance = hideBalance,
            s = s,
            onSaveReceivable = vm::saveReceivable,
            onCollect = vm::collectReceivable,
            onUndoLast = { vm.undoLastReceivablePayment(it, data) },
            onDeleteReceivable = { vm.deleteReceivable(it, data) },
            onDeleteAllReceivables = { vm.deleteAllReceivables(data) },
            onScrollChanged = onScrollChanged,
        )

        MainTab.SETTINGS -> SettingsScreen(
            data = data,
            userEmail = userEmail,
            from = from,
            to = to,
            biometricEnabled = biometricEnabled,
            autoLogoutMinutes = autoLogoutMinutes,
            s = s,
            onBack = vm::goBackFromSecondary,
            onSetBiometricEnabled = onSetBiometricEnabled,
            onSetAutoLogoutMinutes = onSetAutoLogoutMinutes,
            onBackupExported = vm::markBackupExported,
            onRestoreSnapshot = { vm.restoreSnapshot(data, it) },
            onDeletePeriodHistory = { vm.deletePeriodHistory(data) },
            onDeleteBeforePeriod = { vm.deleteDataBeforePeriod(data) },
            onDeletePeriodAdjustments = { vm.deletePeriodAdjustments(data) },
            onClearAllAdjustments = { vm.clearAllAdjustments(data) },
            onDeleteAllData = { vm.deleteAllData(data) },
            onOpenPrivacy = { vm.selectTab(MainTab.PRIVACY) },
            onOpenTerms = { vm.selectTab(MainTab.TERMS) },
            onSignOut = onSignOut,
            onShowMessage = { vm.showMessage(it) },
        )

        MainTab.PRIVACY -> LegalDocScreen(isPrivacy = true, s = s, onBack = vm::goBackFromSecondary)
        MainTab.TERMS -> LegalDocScreen(isPrivacy = false, s = s, onBack = vm::goBackFromSecondary)
    }
}
