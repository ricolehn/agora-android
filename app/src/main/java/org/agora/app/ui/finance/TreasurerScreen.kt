package org.agora.app.ui.finance

import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.material3.IconButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Description
import org.agora.app.ui.components.pagePadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.key
import org.agora.app.ui.components.isWide
import org.agora.app.ui.components.pageGutter
import org.agora.app.data.model.StandingOrder
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Euro
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.runtime.LaunchedEffect
import org.agora.app.ui.components.PageTitle
import org.agora.app.ui.components.SecondaryButton
import org.agora.app.ui.components.AgoraTextField
import org.agora.app.ui.components.ButtonLabel
import org.agora.app.ui.components.AgoraFabMenu
import org.agora.app.ui.components.FabAction
import org.agora.app.ui.components.IconTile
import org.agora.app.ui.components.PillTabs
import org.agora.app.ui.components.PrimaryButton
import org.agora.app.ui.components.SearchField
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import androidx.compose.material3.LinearProgressIndicator
import org.agora.app.AppContainer
import org.agora.app.R
import org.agora.app.data.BookingHistory
import org.agora.app.data.model.FinanceRequest
import org.agora.app.data.model.FinanceStats
import org.agora.app.data.model.Person
import org.agora.app.data.model.Transaction
import org.agora.app.data.model.User
import org.agora.app.ui.components.AgoraCard
import org.agora.app.ui.components.EmptyState
import org.agora.app.ui.components.GradientCard
import org.agora.app.ui.components.LoadingBox
import org.agora.app.ui.components.LocalContainer
import org.agora.app.ui.components.SectionTitle
import org.agora.app.ui.components.TextInputSheet
import org.agora.app.ui.components.UserAvatar
import org.agora.app.ui.components.containerViewModel
import org.agora.app.ui.components.rememberActionRunner
import org.agora.app.ui.theme.Agora
import org.agora.app.util.Dates
import org.agora.app.util.Money

/**
 * [transactions]: the history as far as it is read ([hasMore]: there is more). [searching]: a search reads the
 * history anew (through API v2 all of it: v2 searches nothing itself).
 */
data class TreasurerState(
    val loading: Boolean = true,
    val stats: FinanceStats = FinanceStats(),
    val pending: List<FinanceRequest> = emptyList(),
    val people: List<Person> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    val searching: Boolean = false,
    val error: String? = null
)

@OptIn(FlowPreview::class)
class TreasurerViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(TreasurerState())
    val state = _state.asStateFlow()
    val search = MutableStateFlow("")
    private var loadJob: Job? = null
    private var historyJob: Job? = null
    /** The history on screen: read on page by page ([loadMore]). */
    private var history: BookingHistory? = null

    init {
        reload()
        // Finance data only changes with "all" updates (events and chat messages have their own areas)
        viewModelScope.launch { c.store.serverChanges.collect { areas -> if ("all" in areas) reload() } }
        viewModelScope.launch { search.drop(1).debounce(350).distinctUntilChanged().collect { reloadHistory() } }
    }

    fun reload() {
        loadJob?.cancel()
        historyJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                coroutineScope {
                    val stats = async { c.repo.stats() }
                    val requests = async { c.repo.allRequests().filter { it.status == "pending" } }
                    val people = async { c.repo.allPeople().sortedBy { it.name.lowercase() } }
                    val loaded = async { c.repo.bookingHistory(search.value).also { it.loadMore() } }.await()
                    history = loaded
                    _state.value = TreasurerState(
                        loading = false, stats = stats.await(), pending = requests.await(), people = people.await(),
                        transactions = loaded.items, hasMore = loaded.hasMore
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, loadingMore = false, searching = false, error = e.message) }
            }
        }
    }

    /** The history for the search as it is now (the rest of the page stays). */
    private fun reloadHistory() {
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            _state.update { it.copy(searching = true, loadingMore = false) }
            try {
                val loaded = c.repo.bookingHistory(search.value).also { it.loadMore() }
                history = loaded
                _state.update { it.copy(transactions = loaded.items, hasMore = loaded.hasMore, searching = false) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(searching = false) }
            }
        }
    }

    fun loadMore() {
        val current = history ?: return
        if (_state.value.loadingMore || _state.value.searching || !current.hasMore) return
        _state.update { it.copy(loadingMore = true) }
        historyJob = viewModelScope.launch {
            try {
                current.loadMore()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Stays as it is; "load more" can be tapped again
            }
            _state.update { if (history === current) it.copy(transactions = current.items, hasMore = current.hasMore, loadingMore = false) else it.copy(loadingMore = false) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreasurerScreen(user: User, contentPadding: PaddingValues) {
    val vm = containerViewModel { TreasurerViewModel(it) }
    val locale = Dates.locale(LocalContext.current)
    val state by vm.state.collectAsStateWithLifecycle()
    val query by vm.search.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var peopleFilter by rememberSaveable { mutableStateOf("") }
    var selectedTx by remember { mutableStateOf<Transaction?>(null) }
    var editingTx by remember { mutableStateOf<Transaction?>(null) }
    var openRequest by remember { mutableStateOf<FinanceRequest?>(null) }
    var reportOpen by rememberSaveable { mutableStateOf(false) }
    val store = LocalContainer.current.store
    // Expenses show the issuer's picture: their uid from the member records by name (like the web)
    val uidByName = remember(state.people) { state.people.filter { it.uid.isNotBlank() }.associate { it.name.trim().lowercase() to it.uid } }
    var entryKind by rememberSaveable { mutableStateOf<String?>(null) }
    val canManage = user.canManageFinances || user.owner
    // "Open member" from a booking's details: the member list shows the card opened
    var openPersonId by rememberSaveable { mutableStateOf<String?>(null) }
    // The member shown beside the list in two panes; in one pane the card opened last (it opens again in one pane)
    var chosenId by rememberSaveable { mutableStateOf<String?>(null) }
    // From 760dp of page two panes (web: from 1100px): the history beside the balance and the open requests, which stay
    // in reach while it scrolls; the member list beside the chosen member
    val twoPanes = isWide()
    fun avatarUid(tx: Transaction): String? = when (tx.type) { "pay" -> tx.personUid; "exp" -> uidByName[tx.who.trim().lowercase()]; else -> null }
    val tabs = listOf(
        stringResource(R.string.finances_sub_history) to Icons.Outlined.Schedule,
        stringResource(R.string.finances_sub_members) to Icons.Outlined.People
    )
    val firstLoad = state.loading && state.transactions.isEmpty() && state.people.isEmpty()

    // The history: its title with the report, the search and the bookings by day
    fun LazyListScope.history(first: Boolean) {
        item(key = "history-title") {
            // Financial report as PDF (like the web's "Bericht erstellen")
            PageTitle(stringResource(R.string.nav_history), Modifier.padding(top = if (first) 0.dp else 8.dp)) {
                SecondaryButton(onClick = { reportOpen = true }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                    ButtonLabel(stringResource(R.string.report_create), Icons.Outlined.Description)
                }
            }
        }
        item(key = "history-search") {
            Column {
                SearchField(query, { vm.search.value = it }, stringResource(R.string.search_transactions))
                // A search reads the history anew (through API v2 all of it): a quiet line while it does
                AnimatedVisibility(state.searching) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).clip(CircleShape))
                }
            }
        }
        if (state.transactions.isEmpty() && !state.searching) item { EmptyState(Icons.Outlined.Receipt, stringResource(R.string.no_transactions)) }
        // Grouped by day like the PWA's history
        state.transactions.groupBy { it.date.take(10) }.forEach { (day, txs) ->
            item(key = "day-$day") {
                Text(Dates.short(day, locale), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp))
            }
            items(txs, key = { "tx-${it.type}-${it.id}" }) { tx ->
                TransactionRow(tx, avatarUid(tx)) { selectedTx = tx }
            }
        }
        if (state.hasMore) item {
            TextButton(onClick = vm::loadMore, enabled = !state.loadingMore && !state.searching, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.load_more))
            }
        }
    }

    // Paying members only, overdue first. In one pane the cards open in place like the PWA; in two the chosen one is
    // marked and shows beside the list
    fun LazyListScope.members() {
        item(key = "people-title") { PageTitle(stringResource(R.string.people_title)) }
        item(key = "people-search") { SearchField(peopleFilter, { peopleFilter = it }, stringResource(R.string.search_members)) }
        val paying = state.people.filter { it.pays && (peopleFilter.isBlank() || it.name.contains(peopleFilter.trim(), ignoreCase = true)) }
            .sortedBy { it.name.lowercase() }
        val overdue = paying.filter { it.statusMeta.isOverdue }
        val current = paying.filterNot { it.statusMeta.isOverdue }
        if (paying.isEmpty()) item { EmptyState(Icons.Outlined.People, stringResource(R.string.no_members)) }
        val card: @Composable (Person) -> Unit = { person ->
            ExpandablePersonCard(
                person, canManage, onChanged = vm::reload,
                open = person.id == openPersonId || (!twoPanes && person.id == chosenId), onOpened = { openPersonId = null },
                onToggled = { opened -> if (opened) chosenId = person.id else if (chosenId == person.id) chosenId = null },
                chosen = twoPanes && person.id == chosenId,
                onChoose = if (twoPanes) ({ chosenId = person.id }) else null
            )
        }
        if (overdue.isNotEmpty()) {
            item(key = "h-overdue") { SectionTitle(stringResource(R.string.overdue_header), count = overdue.size, color = Agora.colors.danger) }
            items(overdue, key = { "person-${it.id}" }) { card(it) }
        }
        if (current.isNotEmpty()) {
            item(key = "h-current") { SectionTitle(stringResource(R.string.current_members_header), count = current.size, color = Agora.colors.success) }
            items(current, key = { "person-${it.id}" }) { card(it) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (twoPanes) {
            val gutter = pageGutter()
            // Room under the lists for the "+" button
            val bottom = contentPadding.calculateBottomPadding() + 96.dp
            Column(Modifier.fillMaxSize()) {
                PillTabs(tabs, selected = tab, onSelect = { tab = it },
                    modifier = Modifier.padding(start = gutter, end = gutter, top = contentPadding.calculateTopPadding() + 4.dp, bottom = 8.dp))
                // Each pane scrolls on its own; their lists keep room beside the cards for the shadows (scrolling clips)
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    PullToRefreshBox(isRefreshing = state.loading && state.transactions.isNotEmpty(), onRefresh = vm::reload, modifier = Modifier.weight(1f).fillMaxHeight()) {
                        LazyColumn(
                            Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = gutter, end = PaneGap / 2, top = 8.dp, bottom = bottom),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (firstLoad) item { LoadingBox() }
                            else if (tab == 0) history(first = true)
                            else members()
                        }
                    }
                    if (tab == 0) Column(
                        Modifier
                            .width(SideColumnWidth + PaneGap / 2 + gutter)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(start = PaneGap / 2, end = gutter, top = 8.dp, bottom = bottom),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // The balance on top, the requests under it (web: the requests move below the balance)
                        if (!firstLoad) BalanceCard(state.stats.totalBalance)
                        if (state.pending.isNotEmpty()) OpenRequestsCard(state.pending, onOpen = { openRequest = it })
                    } else PersonPane(
                        state.people.firstOrNull { it.id == chosenId }, canManage, onChanged = vm::reload,
                        Modifier.weight(1.15f).fillMaxHeight().padding(start = PaneGap / 2, end = gutter, top = 8.dp, bottom = bottom)
                    )
                }
            }
        } else PullToRefreshBox(isRefreshing = state.loading && state.transactions.isNotEmpty(), onRefresh = vm::reload, modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                contentPadding = pagePadding(contentPadding.calculateTopPadding() + 4.dp, contentPadding.calculateBottomPadding() + 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "tabs") { PillTabs(tabs, selected = tab, onSelect = { tab = it }) }
                if (firstLoad) item { LoadingBox() }
                else if (tab == 0) {
                    // Same order as the PWA: open requests, balance, history
                    if (state.pending.isNotEmpty()) item(key = "requests") { OpenRequestsCard(state.pending, onOpen = { openRequest = it }) }
                    item(key = "balance") { BalanceCard(state.stats.totalBalance) }
                    history(first = false)
                } else members()
            }
        }
        // Native M3 "+" menu: record a donation or book an expense
        if (canManage) AgoraFabMenu(
            listOf(
                FabAction(stringResource(R.string.action_capture_donation), Icons.Outlined.VolunteerActivism) { entryKind = "donation" },
                FabAction(stringResource(R.string.action_book_expense), Icons.Outlined.Receipt) { entryKind = "expense" }
            ),
            stringResource(R.string.add),
            Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = contentPadding.calculateBottomPadding())
        )
    }

    selectedTx?.let { tx ->
        BookingDetailSheet(
            tx, canEdit = canManage,
            onEdit = { editingTx = tx },
            onChanged = { vm.reload(); store.refreshInBackground() },
            onDismiss = { selectedTx = null },
            person = state.people.firstOrNull { tx.type == "pay" && it.id == tx.personId },
            avatarUid = avatarUid(tx),
            onOpenMember = { person ->
                openPersonId = person.id
                chosenId = person.id
                peopleFilter = person.name
                tab = 1
            }
        )
    }
    // Treasurers change or delete a booking from its details, like the web's edit button; the member's own fee card
    // follows when it was one of their payments
    editingTx?.let { tx ->
        EditBookingSheet(tx, person = state.people.firstOrNull { it.id == tx.personId }, onDismiss = { editingTx = null },
            onChanged = { vm.reload(); store.refreshInBackground() })
    }
    if (reportOpen) ReportSheet(state.people, onDismiss = { reportOpen = false })
    openRequest?.let { request ->
        RequestDetailSheet(request, canDecide = canManage, onDismiss = { openRequest = null }, onDecided = { vm.reload(); store.refreshInBackground() },
            person = state.people.firstOrNull { it.id == request.personId })
    }
    entryKind?.let { kind -> FinanceEntrySheet(kind, onDismiss = { entryKind = null }, onSaved = vm::reload) }
}

/** Width of the column beside the history (web: 340px) and the gap between two panes (web: 32px). */
private val SideColumnWidth = 340.dp
private val PaneGap = 32.dp

/** The cash balance on the lagoon gradient. */
@Composable
private fun BalanceCard(balance: Double) {
    GradientCard(Agora.colors.heroGradient) {
        Text(
            stringResource(R.string.total_balance).uppercase(), color = Color.White,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
            modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.15f)).padding(horizontal = 14.dp, vertical = 6.dp)
        )
        Text(Money.format(balance), color = Color.White, style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 10.dp))
    }
}

/**
 * History row like the PWA: payments and expenses show the person's picture (initials without one; expenses with a small
 * red badge), donations the purple tile; who, description, signed amount.
 */
@Composable
private fun TransactionRow(tx: Transaction, avatarUid: String?, onClick: () -> Unit) {
    val (icon, tint) = txTypeStyle(tx)
    AgoraCard(onClick = onClick, contentPadding = PaddingValues(12.dp), shape = RoundedCornerShape(18.dp), elevation = 3.dp, border = BorderStroke(1.dp, Agora.colors.hairline)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (tx.type != "don" && tx.who.isNotBlank()) Box(Modifier.size(40.dp)) {
                UserAvatar(avatarUid, tx.who, 40.dp)
                if (tx.type == "exp") Box(
                    Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp).size(18.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface).padding(2.dp)
                        .clip(CircleShape).background(Agora.colors.danger),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.Euro, null, Modifier.size(10.dp), tint = Color.White) }
            } else Box(Modifier.size(40.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(20.dp), tint = tint)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(txTitle(tx), style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (tx.description.isNotBlank() || !tx.receipt.isNullOrBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tx.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (!tx.receipt.isNullOrBlank()) Icon(Icons.Outlined.AttachFile, null, Modifier.padding(start = 4.dp).size(14.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
            Text(
                Money.signed(tx.amount, tx.isIncome),
                style = MaterialTheme.typography.titleSmall,
                color = if (tx.isIncome) Agora.colors.success else Agora.colors.danger
            )
        }
    }
}

/** Who a booking is from or for; a donation without a name is "Donation" (the old API named it "Spende" itself). */
@Composable
internal fun txTitle(tx: Transaction): String = tx.who.ifBlank { if (tx.type == "don") stringResource(R.string.tx_type_donation) else "" }

/** Type tile of a transaction: payment green, donation purple, expense red. */
@Composable
internal fun txTypeStyle(tx: Transaction): Pair<androidx.compose.ui.graphics.vector.ImageVector, Color> = when (tx.type) {
    "exp" -> Icons.Outlined.Euro to Agora.colors.danger
    "don" -> Icons.Outlined.FavoriteBorder to Color(0xFF8B5CF6)
    else -> Icons.Outlined.Person to Agora.colors.success
}

/**
 * Member card of the Beitragsliste like web v3.1 (.person-item): picture or initials, name up to two lines, status,
 * a quiet tinted "paid until" pill and the chevron on the far right. Tapping opens the card in place: the fee state
 * (round symbol, state, paid until, open amount, fee and status), compact actions, standing orders as calm rows and
 * the combined history ([PersonDetails]). [onToggled] hears it open or close.
 *
 * In two panes ([onChoose] set) it doesn't open: tapped it is chosen, and the chosen one ([chosen]) is marked with a
 * ring while its details show beside the list ([PersonPane]).
 */
@Composable
private fun ExpandablePersonCard(
    person: Person,
    canManage: Boolean,
    onChanged: () -> Unit,
    open: Boolean = false,
    onOpened: () -> Unit = {},
    onToggled: (Boolean) -> Unit = {},
    chosen: Boolean = false,
    onChoose: (() -> Unit)? = null
) {
    var expanded by rememberSaveable(person.id) { mutableStateOf(open) }
    // Asked for from a booking's details ("Open member"): opens once, also when it was closed before
    LaunchedEffect(open) {
        if (open) {
            expanded = true
            onOpened()
        }
    }
    val shown = expanded && onChoose == null
    val meta = person.statusMeta
    val color = personStatusColor(person)
    val surface = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary
    val ring = Agora.colors.brand.copy(alpha = 0.2f)
    val standingOrderCovers = meta.isActiveStandingOrder && !meta.isOverdue
    val chevronTurn by animateFloatAsState(if (shown) 90f else 0f, label = "chevron")

    AgoraCard(
        contentPadding = PaddingValues(0.dp), shape = RoundedCornerShape(18.dp), elevation = 3.dp,
        border = BorderStroke(1.dp, if (chosen) primary else Agora.colors.hairline),
        // The chosen one in two panes: a soft ring around it (web: border-primary, 2px ring)
        modifier = Modifier.drawBehind {
            if (!chosen) return@drawBehind
            val width = 3.dp.toPx()
            drawRoundRect(
                ring, Offset(-width, -width), Size(size.width + 2 * width, size.height + 2 * width),
                CornerRadius(18.dp.toPx() + width)
            )
        }
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable {
                    if (onChoose != null) onChoose()
                    else {
                        expanded = !expanded
                        onToggled(expanded)
                    }
                }
                .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PersonName(person, 42.dp, Modifier.weight(1f).padding(end = 8.dp))
            // The tinted month already tells the state; without it (standing order) the state in words
            Column(Modifier.widthIn(max = 150.dp), horizontalAlignment = Alignment.End) {
                if (!standingOrderCovers) Text(
                    paidUntilText(person), color = color, maxLines = 1,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                    modifier = Modifier.clip(CircleShape).background(color.copy(alpha = 0.14f).compositeOver(surface)).padding(horizontal = 10.dp, vertical = 3.dp)
                )
                else Text(statusMetaText(meta.text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End, maxLines = 2)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.padding(start = 4.dp).size(20.dp).rotate(chevronTurn),
                tint = if (shown || chosen) primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f))
        }
        AnimatedVisibility(shown) {
            Column {
                HorizontalDivider(color = Agora.colors.hairline)
                PersonDetails(person, canManage, onChanged)
            }
        }
    }
}

/** Picture (or initials) of [person] at [size], the name in up to two lines and the status under it. */
@Composable
private fun PersonName(person: Person, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        UserAvatar(person.uid.ifBlank { null }, person.name, size)
        Column(Modifier.padding(start = 12.dp)) {
            Text(person.name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp, lineHeight = 19.sp), fontWeight = FontWeight.SemiBold,
                color = Agora.colors.heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(statusName(person.effectiveStatus), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

/**
 * What an opened member shows, in its card or beside the list: the fee state, the treasury's actions, the standing
 * orders and the combined history. The full record (payments, history) loads as it shows, like the web's lazy
 * "Lade Verlauf…".
 */
@Composable
private fun PersonDetails(person: Person, canManage: Boolean, onChanged: () -> Unit) {
    val container = LocalContainer.current
    val locale = Dates.locale(LocalContext.current)
    val appData by container.store.data.collectAsStateWithLifecycle()
    var booking by rememberSaveable { mutableStateOf(false) }
    var changingStatus by rememberSaveable { mutableStateOf(false) }
    var managingOrder by remember { mutableStateOf<StandingOrder?>(null) }
    var detail by remember { mutableStateOf<Person?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload, person) { detail = runCatching { container.repo.person(person.id) }.getOrNull() ?: person }
    val p = detail ?: person
    val surface = MaterialTheme.colorScheme.surface
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PersonStatusHero(p, appData.fees, showDetails = true, compact = true)
        if (canManage) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MemberAction(stringResource(R.string.record_payment_btn), Icons.Outlined.Payments, Agora.colors.success, Modifier.weight(1f)) { booking = true }
            MemberAction(stringResource(R.string.status_btn), Icons.Outlined.SwapHoriz, Color(0xFF6366F1), Modifier.weight(1f)) { changingStatus = true }
        }
        if (p.standingOrders.isNotEmpty()) {
            SectionTitle(stringResource(if (p.standingOrders.size == 1) R.string.standing_order else R.string.standing_orders), Modifier.padding(top = 2.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(surface).border(1.dp, Agora.colors.hairline, RoundedCornerShape(16.dp))
            ) {
                p.standingOrders.forEachIndexed { index, so ->
                    if (index > 0) HorizontalDivider(color = Agora.colors.hairline)
                    StandingOrderRow(so, canManage, locale) { managingOrder = so }
                }
            }
        }
        SectionTitle(stringResource(R.string.history_label))
        if (detail == null) LoadingBox() else FinanceTimeline(p, plainStatus = true)
    }
    if (booking) BookPaymentSheet(p, onDismiss = { booking = false }, onSaved = { reload++; onChanged() })
    if (changingStatus) ChangeStatusSheet(p, onDismiss = { changingStatus = false }, onSaved = { reload++; onChanged() })
    managingOrder?.let { order ->
        ManageStandingOrderSheet(p, order, onDismiss = { managingOrder = null }, onSaved = { reload++; onChanged() })
    }
}

/**
 * The chosen member beside the list in two panes (web: PersonPane): a card with the picture, name and status on top
 * and the same details as an opened card, as high as its content and at most the pane, scrolling within. Until one is
 * chosen it says so.
 */
@Composable
private fun PersonPane(person: Person?, canManage: Boolean, onChanged: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier) {
        if (person == null) {
            EmptyState(
                Icons.Outlined.People, stringResource(R.string.people_pick_title), stringResource(R.string.people_pick_text),
                Modifier.padding(top = 48.dp)
            )
            return@Box
        }
        AgoraCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp), shape = RoundedCornerShape(20.dp), elevation = 3.dp, border = BorderStroke(1.dp, Agora.colors.hairline)) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                PersonName(person, 48.dp, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp))
                HorizontalDivider(color = Agora.colors.hairline)
                // Another member: its own details (sheets, loaded record) from the start
                key(person.id) { PersonDetails(person, canManage, onChanged) }
            }
        }
    }
}

/** Compact action of an opened member card: a small round tinted icon beside the label (web: .member-action). */
@Composable
private fun MemberAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.05f).compositeOver(surface)),
        border = BorderStroke(1.dp, color.copy(alpha = 0.16f)),
        modifier = modifier.fillMaxHeight()
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 9.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(color.copy(alpha = 0.14f).compositeOver(surface)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(15.dp), tint = color)
            }
            Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 15.sp), color = Agora.colors.heading,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 7.dp))
        }
    }
}

/** A standing order as a calm row (web: .so-row): round icon, "50,00 € im Monat", start · end · note, state, edit. */
@Composable
private fun StandingOrderRow(so: StandingOrder, canManage: Boolean, locale: java.util.Locale, onManage: () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    val ended = so.endDate?.let { it.take(10) < Dates.todayIso() } == true
    Row(
        Modifier.fillMaxWidth().alpha(if (ended) 0.6f else 1f).padding(start = 12.dp, end = 10.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Agora.colors.brand.copy(alpha = 0.12f).compositeOver(surface)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Autorenew, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            val amount = Money.format(so.amount)
            val text = stringResource(R.string.fee_per_month, amount)
            Text(
                buildAnnotatedString {
                    append(text)
                    val at = text.indexOf(amount)
                    if (at >= 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Agora.colors.heading), at, at + amount.length)
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val facts = listOfNotNull(
                stringResource(R.string.so_start_date, Dates.short(so.startDate, locale)),
                so.endDate?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.so_end_date, Dates.short(it, locale)) },
                so.note.takeIf { it.isNotBlank() && it != "Ohne Notiz" && it != "No note" }
            ).joinToString(" · ")
            Text(facts, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        val stateColor = if (ended) MaterialTheme.colorScheme.onSurfaceVariant else Agora.colors.success
        Text(
            stringResource(if (ended) R.string.so_state_ended else R.string.so_state_active), color = stateColor,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.clip(CircleShape).background(if (ended) Agora.colors.surfaceAlt else stateColor.copy(alpha = 0.13f).compositeOver(surface))
                .padding(horizontal = 9.dp, vertical = 3.dp)
        )
        // End (also retroactively) or remove the order, like the web's edit button
        if (canManage) IconButton(onClick = onManage, modifier = Modifier.padding(start = 4.dp).size(36.dp)) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(Agora.colors.surfaceAlt).border(1.dp, Agora.colors.hairline, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Edit, stringResource(R.string.so_manage), Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
