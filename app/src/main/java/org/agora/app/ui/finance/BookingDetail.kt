package org.agora.app.ui.finance

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Euro
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import java.time.LocalDate
import kotlin.math.abs
import org.agora.app.R
import org.agora.app.data.Bookings
import org.agora.app.data.model.Person
import org.agora.app.data.model.Transaction
import org.agora.app.ui.components.AgoraSheet
import org.agora.app.ui.components.ButtonLabel
import org.agora.app.ui.components.ButtonProgress
import org.agora.app.ui.components.CapsLabel
import org.agora.app.ui.components.ConfirmSheet
import org.agora.app.ui.components.InfoGroup
import org.agora.app.ui.components.InfoTile
import org.agora.app.ui.components.LocalContainer
import org.agora.app.ui.components.Pill
import org.agora.app.ui.components.PillTabs
import org.agora.app.ui.components.PrimaryButton
import org.agora.app.ui.components.SecondaryButton
import org.agora.app.ui.components.SecondaryStyle
import org.agora.app.ui.components.SectionTitle
import org.agora.app.ui.components.UserAvatar
import org.agora.app.ui.components.rememberActionRunner
import org.agora.app.ui.components.rememberSheetController
import org.agora.app.ui.components.softShadow
import org.agora.app.ui.media.ReceiptViewer
import org.agora.app.ui.theme.Agora
import org.agora.app.util.Dates
import org.agora.app.util.Money

/**
 * The layouts proposed for the details of a booking of the history, to choose one of them:
 * - [Receipt] (A, "Beleg"): the amount on a receipt with its facts below a torn edge, the receipts as a grid, delete
 *   and edit at the bottom.
 * - [Member] (B, "Mitglied"): who it is from or for in front - their picture in the head, a member's fee account -,
 *   the day as a calendar leaf beside the amount, the note as a quote, the receipts in a row.
 * - [Banking] (C, "Banking"): picture, name and amount in the middle like a banking app, the actions as round buttons,
 *   the facts as rows of the event page.
 * - [Timeline] (D, "Verlauf"): the booking among the other bookings of the same member, donor or issuer; a tap on one
 *   of them opens it in its place.
 */
enum class BookingDetailStyle(val letter: String) { Receipt("A"), Member("B"), Banking("C"), Timeline("D") }

/** What every layout shows of a booking, worked out once. */
private class BookingFacts(
    val tx: Transaction,
    val typeLabel: String,
    val icon: ImageVector,
    val tint: Color,
    val amount: String,
    val amountColor: Color,
    /** Who it is from or for; a donation without a name is anonymous. */
    val name: String,
    val hasName: Boolean,
    /** "Member", "Donor" or "Issued by". */
    val whoLabel: String,
    /** "Note" (payments) or "Description". */
    val noteLabel: String,
    val note: String?,
    val date: LocalDate?,
    /** "Mittwoch, 3. Dezember 2026" */
    val dateLong: String,
    /** "Mi., 3. Dez. 2026" */
    val dateCompact: String,
    /** "03.12.26" */
    val dateShort: String,
    val receipts: List<String>
)

@Composable
private fun bookingFacts(tx: Transaction): BookingFacts {
    val locale = Dates.locale(LocalContext.current)
    val (icon, tint) = txTypeStyle(tx)
    val date = Dates.parse(tx.date)
    return BookingFacts(
        tx = tx,
        typeLabel = stringResource(when (tx.type) { "exp" -> R.string.tx_type_expense; "don" -> R.string.tx_type_donation; else -> R.string.tx_type_payment }),
        icon = icon,
        tint = tint,
        amount = Money.signed(tx.amount, tx.isIncome),
        amountColor = if (tx.isIncome) Agora.colors.success else Agora.colors.danger,
        name = tx.who.trim().ifBlank { stringResource(R.string.booking_detail_anonymous) },
        hasName = tx.who.isNotBlank(),
        whoLabel = stringResource(when (tx.type) { "exp" -> R.string.issuer; "don" -> R.string.donor_name; else -> R.string.booking_detail_member }),
        noteLabel = stringResource(if (tx.type == "pay") R.string.note else R.string.description),
        note = tx.description.trim().takeIf { it.isNotEmpty() },
        date = date,
        dateLong = date?.let { Dates.long(it, locale) } ?: tx.date,
        dateCompact = date?.let { Dates.compact(it, locale) } ?: tx.date,
        dateShort = Dates.short(tx.date, locale),
        receipts = receiptFiles(tx.receipt)
    )
}

/** What can be done from a booking's details; null: not offered here. */
private class BookingActions(
    val edit: (() -> Unit)?,
    val delete: (() -> Unit)?,
    val openMember: (() -> Unit)?,
    val openReceipt: (Int) -> Unit,
    val copy: () -> Unit,
    /** A deletion is on its way. */
    val busy: Boolean
)

/**
 * A booking of the history with all its details, as a pull-up sheet in the layout [style]. [canEdit]: those who
 * manage the finances edit it ([onEdit] opens the edit sheet once this one is closed) and delete it - after a
 * confirmation, as in the edit sheet; [onChanged] reloads the history then. [person]: the member of a payment (their
 * fee account), [avatarUid]: the picture of the member or of who issued an expense. [history]: the bookings loaded so
 * far ([historyComplete]: all of them), for the other bookings of the same person ([BookingDetailStyle.Timeline],
 * [onOpenBooking] opens one of them in this one's place). [onOpenMember]: to the member in the member list.
 * [onStyle]: the row to switch between the layouts while they are compared (none without it).
 */
@Composable
internal fun BookingDetailSheet(
    tx: Transaction,
    style: BookingDetailStyle,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onChanged: () -> Unit,
    onDismiss: () -> Unit,
    person: Person? = null,
    avatarUid: String? = null,
    history: List<Transaction> = emptyList(),
    historyComplete: Boolean = true,
    onOpenMember: ((Person) -> Unit)? = null,
    onOpenBooking: (Transaction) -> Unit = {},
    onStyle: ((BookingDetailStyle) -> Unit)? = null
) {
    val context = LocalContext.current
    val container = LocalContainer.current
    val sheet = rememberSheetController(onDismiss)
    val runner = rememberActionRunner()
    val f = bookingFacts(tx)
    var confirmDelete by remember { mutableStateOf(false) }
    var viewing by remember(tx) { mutableStateOf<Int?>(null) }
    val deletedMsg = stringResource(when (tx.type) { "don" -> R.string.toast_donation_deleted; "exp" -> R.string.toast_expense_deleted; else -> R.string.toast_payment_deleted })
    val goneMsg = stringResource(R.string.booking_gone)
    val copiedMsg = stringResource(R.string.booking_detail_copied)
    val copyText = listOfNotNull(f.typeLabel, tx.who.trim().takeIf { it.isNotEmpty() }, f.amount, f.dateShort, f.note).joinToString(" · ")
    val member = person?.takeIf { tx.type == "pay" }
    val actions = BookingActions(
        edit = if (canEdit) ({ sheet.dismiss(onEdit) }) else null,
        delete = if (canEdit) ({ confirmDelete = true }) else null,
        openMember = if (member != null && onOpenMember != null) ({ sheet.dismiss { onOpenMember(member) } }) else null,
        openReceipt = { viewing = it },
        copy = {
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Agora", copyText))
            // Android 13 and newer confirm a copy themselves
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) runner.show(copiedMsg)
        },
        busy = runner.busy
    )
    AgoraSheet(
        title = when (style) {
            BookingDetailStyle.Receipt, BookingDetailStyle.Banking -> f.typeLabel
            BookingDetailStyle.Member, BookingDetailStyle.Timeline -> f.name
        },
        subtitle = when (style) {
            BookingDetailStyle.Receipt, BookingDetailStyle.Banking -> f.dateCompact
            BookingDetailStyle.Member -> f.typeLabel
            BookingDetailStyle.Timeline -> "${f.typeLabel} · ${f.dateCompact}"
        },
        icon = f.icon,
        iconTint = f.tint,
        leading = if (style == BookingDetailStyle.Member) ({ BookingAvatar(f, avatarUid, 44.dp) }) else null,
        onDismiss = onDismiss,
        controller = sheet,
        actions = sheetFooter(style, actions)
    ) {
        if (onStyle != null) StyleSwitcher(style, onStyle)
        when (style) {
            BookingDetailStyle.Receipt -> ReceiptLayout(f, actions)
            BookingDetailStyle.Member -> MemberLayout(f, actions, member)
            BookingDetailStyle.Banking -> BankingLayout(f, actions, avatarUid)
            BookingDetailStyle.Timeline -> TimelineLayout(f, actions, member, history, historyComplete, onOpenBooking)
        }
    }
    // Deleted meanwhile or changed by someone else: nothing is deleted, the history is reloaded and says so
    if (confirmDelete) ConfirmSheet(
        title = stringResource(R.string.booking_delete),
        text = stringResource(R.string.booking_delete_confirm),
        confirmLabel = stringResource(R.string.delete),
        destructive = true,
        onConfirm = {
            runner.run {
                val message = try {
                    container.repo.deleteBooking(tx)
                    deletedMsg
                } catch (e: Bookings.GoneException) {
                    goneMsg
                }
                onChanged()
                sheet.dismiss()
                runner.show(message)
            }
        },
        onDismiss = { confirmDelete = false }
    )
    viewing?.let { start -> ReceiptViewer(f.receipts.map(container.repo::receiptUrl), f.receipts, start, onClose = { viewing = null }) }
}

/** The buttons pinned to the bottom: A delete and edit, B the member and edit, C none (its actions are round buttons), D edit. */
private fun sheetFooter(style: BookingDetailStyle, a: BookingActions): (@Composable RowScope.() -> Unit)? {
    val edit = a.edit
    val openMember = a.openMember
    val deleteAndEdit: @Composable RowScope.() -> Unit = {
        SecondaryButton(onClick = { a.delete?.invoke() }, enabled = !a.busy, style = SecondaryStyle.Danger, modifier = Modifier.weight(1f).height(46.dp)) {
            if (a.busy) ButtonProgress() else ButtonLabel(stringResource(R.string.delete), Icons.Outlined.DeleteOutline)
        }
        PrimaryButton(onClick = { edit?.invoke() }, enabled = !a.busy, modifier = Modifier.weight(1.4f).height(46.dp)) {
            ButtonLabel(stringResource(R.string.edit), Icons.Outlined.Edit)
        }
    }
    val memberAndEdit: @Composable RowScope.() -> Unit = {
        if (openMember != null) SecondaryButton(onClick = openMember, modifier = Modifier.weight(1f).height(46.dp)) {
            ButtonLabel(stringResource(R.string.booking_detail_open_member), Icons.Outlined.Person)
        }
        if (edit != null) PrimaryButton(onClick = edit, modifier = Modifier.weight(1f).height(46.dp)) {
            ButtonLabel(stringResource(R.string.edit), Icons.Outlined.Edit)
        }
    }
    val editOnly: @Composable RowScope.() -> Unit = {
        PrimaryButton(onClick = { edit?.invoke() }, modifier = Modifier.weight(1f).height(46.dp)) {
            ButtonLabel(stringResource(R.string.edit), Icons.Outlined.Edit)
        }
    }
    return when (style) {
        BookingDetailStyle.Receipt -> deleteAndEdit.takeIf { edit != null }
        BookingDetailStyle.Member -> memberAndEdit.takeIf { edit != null || openMember != null }
        BookingDetailStyle.Banking -> null
        BookingDetailStyle.Timeline -> editOnly.takeIf { edit != null }
    }
}

/** While the layouts are compared: A B C D on top of the sheet, to switch between them on the same booking. */
@Composable
private fun StyleSwitcher(style: BookingDetailStyle, onStyle: (BookingDetailStyle) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.TouchApp, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        CapsLabel(stringResource(R.string.booking_detail_preview), Modifier.padding(start = 6.dp, end = 10.dp))
        PillTabs(
            BookingDetailStyle.entries.map { it.letter to null }, selected = style.ordinal,
            onSelect = { onStyle(BookingDetailStyle.entries[it]) }, modifier = Modifier.weight(1f)
        )
    }
}

// ---------- A: "Beleg" ----------

@Composable
private fun ReceiptLayout(f: BookingFacts, a: BookingActions) {
    val cut = MaterialTheme.colorScheme.surface
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Agora.colors.surfaceAlt)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CapsLabel(stringResource(if (f.tx.isIncome) R.string.booking_detail_income else R.string.tx_type_expense), color = f.amountColor)
            Text(f.amount, style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp, lineHeight = 40.sp), color = Agora.colors.heading,
                modifier = Modifier.padding(top = 4.dp))
            if (f.tx.isAuto) Pill(stringResource(R.string.standing_order), MaterialTheme.colorScheme.primary, icon = Icons.Outlined.Autorenew, modifier = Modifier.padding(top = 10.dp))
        }
        TicketTear(cut)
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            TicketRow(f.whoLabel, f.name)
            TicketRow(stringResource(R.string.date), f.dateLong)
            TicketRow(stringResource(R.string.booking_detail_booking), stringResource(if (f.tx.isAuto) R.string.standing_order else R.string.booking_detail_single))
            if (f.receipts.isNotEmpty()) TicketRow(stringResource(R.string.receipts), "${f.receipts.size}")
        }
        if (f.note != null) {
            TicketTear(cut)
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 18.dp)) {
                CapsLabel(f.noteLabel)
                Text(f.note, style = MaterialTheme.typography.bodyLarge, color = Agora.colors.heading, modifier = Modifier.padding(top = 4.dp))
            }
        } else Spacer(Modifier.height(10.dp))
    }
    if (f.receipts.isNotEmpty()) {
        CapsLabel(pluralStringResource(R.plurals.booking_detail_receipts, f.receipts.size, f.receipts.size), Modifier.padding(top = 4.dp))
        ReceiptGrid(f.receipts, columns = 2, aspect = 3f / 4f, onOpen = a.openReceipt)
    }
}

/** The torn edge of the receipt: a dashed line between two half round cuts in the colour of the sheet ([cut]). */
@Composable
private fun TicketTear(cut: Color) {
    val line = MaterialTheme.colorScheme.outline
    Box(
        Modifier.fillMaxWidth().height(20.dp).drawBehind {
            val radius = 10.dp.toPx()
            val y = size.height / 2
            drawCircle(cut, radius, Offset(0f, y))
            drawCircle(cut, radius, Offset(size.width, y))
            drawLine(
                line, Offset(radius + 8.dp.toPx(), y), Offset(size.width - radius - 8.dp.toPx(), y), strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))
            )
        }
    )
}

@Composable
private fun TicketRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Agora.colors.heading,
            textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

// ---------- B: "Mitglied" ----------

@Composable
private fun MemberLayout(f: BookingFacts, a: BookingActions, member: Person?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            CapsLabel(stringResource(R.string.amount))
            Text(f.amount, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp, lineHeight = 38.sp), color = f.amountColor,
                maxLines = 1, modifier = Modifier.padding(top = 2.dp))
            if (f.tx.isAuto) Pill(stringResource(R.string.standing_order), MaterialTheme.colorScheme.primary, icon = Icons.Outlined.Autorenew, modifier = Modifier.padding(top = 6.dp))
        }
        DayLeaf(f.date, f.tint)
    }
    // A payment: the member's fee account as it is now (as in the member list)
    if (member != null) {
        val appData by LocalContainer.current.store.data.collectAsStateWithLifecycle()
        CapsLabel(stringResource(R.string.booking_detail_fee_account), Modifier.padding(top = 6.dp))
        PersonStatusHero(member, appData.fees, showDetails = true, compact = true)
    }
    if (f.note != null) NoteQuote(f.noteLabel, f.note, f.tint)
    if (f.receipts.isNotEmpty()) {
        CapsLabel(pluralStringResource(R.plurals.booking_detail_receipts, f.receipts.size, f.receipts.size), Modifier.padding(top = 4.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            f.receipts.forEachIndexed { i, file -> ReceiptThumb(file, i, Modifier.size(width = 96.dp, height = 128.dp)) { a.openReceipt(i) } }
        }
    }
}

/** The day of the booking as a calendar leaf: month strip in the colour of the booking, the day, weekday and year. */
@Composable
private fun DayLeaf(date: LocalDate?, tint: Color) {
    val locale = Dates.locale(LocalContext.current)
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.width(66.dp)
            .softShadow(Agora.colors.shadow.copy(alpha = 0.08f), blur = 4.dp, shape = shape, offsetY = 1.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, Agora.colors.hairline, shape),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            date?.let { Dates.monthShort(it, locale) }.orEmpty(), color = Color.White, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, fontSize = 10.sp, lineHeight = 14.sp),
            modifier = Modifier.fillMaxWidth().background(tint).padding(top = 3.dp, bottom = 2.dp)
        )
        Text(date?.dayOfMonth?.toString() ?: "?", style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp, lineHeight = 30.sp),
            color = Agora.colors.heading, modifier = Modifier.padding(top = 3.dp))
        Text(
            date?.let { "${Dates.weekdayShort(it, locale)} · ${it.year}" }.orEmpty(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 13.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(bottom = 7.dp)
        )
    }
}

/** The note or description as a quote: a line in the colour of the booking beside it. */
@Composable
private fun NoteQuote(label: String, note: String, tint: Color) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(top = 4.dp)) {
        Box(Modifier.width(3.dp).fillMaxHeight().clip(CircleShape).background(tint.copy(alpha = 0.55f)))
        Column(Modifier.padding(start = 12.dp)) {
            CapsLabel(label)
            Text(note, style = MaterialTheme.typography.bodyLarge, color = Agora.colors.heading, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

// ---------- C: "Banking" ----------

@Composable
private fun BankingLayout(f: BookingFacts, a: BookingActions, avatarUid: String?) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BookingAvatar(f, avatarUid, 68.dp)
        Text(f.name, style = MaterialTheme.typography.titleLarge, color = Agora.colors.heading, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
        Text(f.amount, style = MaterialTheme.typography.displaySmall.copy(fontSize = 38.sp, lineHeight = 44.sp), color = f.amountColor,
            modifier = Modifier.padding(top = 2.dp))
        if (f.tx.isAuto) Pill(stringResource(R.string.standing_order), MaterialTheme.colorScheme.primary, icon = Icons.Outlined.Autorenew, modifier = Modifier.padding(top = 8.dp))
    }
    val primary = MaterialTheme.colorScheme.primary
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp)) {
        a.edit?.let { QuickAction(Icons.Outlined.Edit, stringResource(R.string.edit), primary, !a.busy, it) }
        if (f.receipts.isNotEmpty()) QuickAction(Icons.Outlined.Receipt, stringResource(R.string.receipts), Agora.colors.warning, true) { a.openReceipt(0) }
        a.openMember?.let { QuickAction(Icons.Outlined.Person, stringResource(R.string.booking_detail_member), Agora.colors.duty, true, it) }
        QuickAction(Icons.Outlined.ContentCopy, stringResource(R.string.booking_detail_copy), neutral, true, a.copy)
        a.delete?.let { QuickAction(Icons.Outlined.DeleteOutline, stringResource(R.string.delete), Agora.colors.danger, !a.busy, it) }
    }
    CapsLabel(stringResource(R.string.booking_detail_details), Modifier.padding(top = 4.dp))
    InfoGroup {
        InfoTile(Icons.Outlined.CalendarMonth, Color(0xFF8B5CF6), stringResource(R.string.date), f.dateLong, grouped = true)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        InfoTile(f.icon, f.tint, f.whoLabel, f.name, grouped = true)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        InfoTile(Icons.Outlined.Autorenew, primary, stringResource(R.string.booking_detail_booking),
            stringResource(if (f.tx.isAuto) R.string.standing_order else R.string.booking_detail_single), grouped = true)
        if (f.note != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoTile(Icons.AutoMirrored.Outlined.StickyNote2, Agora.colors.warning, f.noteLabel, f.note, grouped = true)
        }
    }
    if (f.receipts.isNotEmpty()) {
        CapsLabel(pluralStringResource(R.plurals.booking_detail_receipts, f.receipts.size, f.receipts.size), Modifier.padding(top = 4.dp))
        ReceiptGrid(f.receipts, columns = 3, aspect = 1f, onOpen = a.openReceipt)
    }
}

/** A round action button with its label below, sharing the row with the others. */
@Composable
private fun RowScope.QuickAction(icon: ImageVector, label: String, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(50.dp).clip(CircleShape).background(tint.copy(alpha = 0.11f).compositeOver(surface)).border(1.dp, tint.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, Modifier.size(22.dp), tint = tint.copy(alpha = if (enabled) 1f else 0.4f)) }
        Text(label, style = MaterialTheme.typography.labelMedium, color = Agora.colors.heading, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp))
    }
}

// ---------- D: "Verlauf" ----------

/** How many bookings of the same person the timeline shows at most, the opened one among them. */
private const val TIMELINE_SHOWN = 7

@Composable
private fun TimelineLayout(
    f: BookingFacts, a: BookingActions, member: Person?, history: List<Transaction>, complete: Boolean, onOpen: (Transaction) -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(f.amountColor.copy(alpha = 0.08f)).border(1.dp, f.amountColor.copy(alpha = 0.22f), shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(f.amount, style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp, lineHeight = 34.sp), color = f.amountColor, modifier = Modifier.weight(1f))
        if (f.tx.isAuto) Pill(stringResource(R.string.standing_order), MaterialTheme.colorScheme.primary, icon = Icons.Outlined.Autorenew)
    }
    if (f.note != null) Column {
        CapsLabel(f.noteLabel)
        Text(f.note, style = MaterialTheme.typography.bodyLarge, color = Agora.colors.heading, modifier = Modifier.padding(top = 3.dp))
    }
    if (f.receipts.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        f.receipts.forEachIndexed { i, file -> ReceiptThumb(file, i, Modifier.size(64.dp)) { a.openReceipt(i) } }
    }
    // An anonymous donation belongs to no one: no other bookings to show it among
    if (!f.hasName) return
    val related = remember(f.tx, history) { relatedBookings(f.tx, history) }
    SectionTitle(stringResource(R.string.booking_detail_history_of, f.name))
    if (member != null) MemberStateLine(member)
    Text(
        pluralStringResource(R.plurals.booking_detail_sum, related.size, related.size, Money.format(related.sumOf { abs(it.amount) })),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val at = related.indexOfFirst { it.type == f.tx.type && it.id == f.tx.id }.coerceAtLeast(0)
    val from = (at - TIMELINE_SHOWN / 2).coerceIn(0, (related.size - TIMELINE_SHOWN).coerceAtLeast(0))
    BookingTimeline(related.subList(from, (from + TIMELINE_SHOWN).coerceAtMost(related.size)), f.tx, onOpen)
    if (related.size == 1) Text(stringResource(R.string.booking_detail_no_others, f.name), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (!complete) Text(stringResource(R.string.booking_detail_loaded_only), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
}

/**
 * The bookings of [history] from or for the same member, donor or issuer as [tx] - a payment by its member, the others
 * by the name - newest first, [tx] among them also when the history holds it no more.
 */
internal fun relatedBookings(tx: Transaction, history: List<Transaction>): List<Transaction> {
    val name = tx.who.trim()
    fun same(other: Transaction) = other.type == tx.type && when {
        tx.type == "pay" && tx.personId.isNotBlank() -> other.personId == tx.personId
        else -> name.isNotEmpty() && other.who.trim().equals(name, ignoreCase = true)
    }
    val found = history.filter(::same)
    return (if (found.any { it.id == tx.id }) found else found + tx).sortedByDescending { it.date.take(10) }
}

/** A member's fee account in one line: the state in its colour and "paid until". */
@Composable
private fun MemberStateLine(person: Person) {
    val color = personStatusColor(person)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) { append(statusMetaText(person.statusMeta.text.ifBlank { "Alles in Ordnung" })) }
                append(" · " + stringResource(R.string.user_paid_until) + " ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Agora.colors.heading)) { append(paidUntilText(person)) }
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp)
        )
    }
}

/** The bookings as a line of dots, newest first: the opened one marked, a tap on another one opens it. */
@Composable
private fun BookingTimeline(entries: List<Transaction>, current: Transaction, onOpen: (Transaction) -> Unit) {
    val locale = Dates.locale(LocalContext.current)
    val line = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.fillMaxWidth()) {
        entries.forEachIndexed { index, entry ->
            val isCurrent = entry.type == current.type && entry.id == current.id
            val tint = txTypeStyle(entry).second
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(14.dp))
                    .then(if (isCurrent) Modifier.background(tint.copy(alpha = 0.09f)) else Modifier.clickable { onOpen(entry) })
                    .padding(horizontal = 10.dp)
            ) {
                Column(Modifier.width(16.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.width(2.dp).height(if (isCurrent) 12.dp else 14.dp).background(if (index > 0) line else Color.Transparent))
                    if (isCurrent) Box(Modifier.size(14.dp).clip(CircleShape).background(tint).padding(3.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface))
                    else Box(Modifier.size(10.dp).clip(CircleShape).background(tint.copy(alpha = 0.6f)))
                    Box(Modifier.width(2.dp).weight(1f).background(if (index < entries.lastIndex) line else Color.Transparent))
                }
                Column(Modifier.weight(1f).padding(start = 10.dp, top = 9.dp, bottom = 9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Dates.parse(entry.date)?.let { Dates.compact(it, locale) } ?: entry.date, style = MaterialTheme.typography.titleSmall,
                            color = Agora.colors.heading, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(Money.signed(entry.amount, entry.isIncome), style = MaterialTheme.typography.titleSmall,
                            color = if (entry.isIncome) Agora.colors.success else Agora.colors.danger, modifier = Modifier.padding(start = 8.dp))
                    }
                    Text(
                        if (isCurrent) stringResource(R.string.booking_detail_this) else entry.description.trim().ifEmpty { "–" },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal),
                        color = if (isCurrent) tint else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (!isCurrent) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.align(Alignment.CenterVertically).padding(start = 4.dp).size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            }
        }
    }
}

// ---------- shared ----------

/**
 * Who a booking is from or for as a picture: a member's or issuer's photo (initials without one; an expense with the
 * small red badge of the history), a donation the type's tile.
 */
@Composable
private fun BookingAvatar(f: BookingFacts, uid: String?, size: Dp) {
    val surface = MaterialTheme.colorScheme.surface
    Box(Modifier.size(size)) {
        if (f.tx.type != "don" && f.hasName) UserAvatar(uid, f.tx.who, size)
        else Box(Modifier.fillMaxSize().clip(CircleShape).background(f.tint.copy(alpha = 0.14f).compositeOver(surface)), contentAlignment = Alignment.Center) {
            Icon(f.icon, null, Modifier.size(size * 0.46f), tint = f.tint)
        }
        if (f.tx.type == "exp" && f.hasName) {
            val badge = size * 0.4f
            Box(
                Modifier.align(Alignment.BottomEnd).offset(size * 0.06f, size * 0.06f).size(badge).clip(CircleShape).background(surface)
                    .padding(2.dp).clip(CircleShape).background(f.tint),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Outlined.Euro, null, Modifier.size(badge * 0.55f), tint = Color.White) }
        }
    }
}

/** A receipt as a small picture (a PDF as the receipt sign); a tap opens the receipts full screen. */
@Composable
private fun ReceiptThumb(file: String, index: Int, modifier: Modifier, onOpen: () -> Unit) {
    val context = LocalContext.current
    val url = LocalContainer.current.repo.receiptUrl(file)
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.clip(shape).background(Agora.colors.surfaceAlt).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClickLabel = stringResource(R.string.booking_detail_open_receipt, index + 1), onClick = onOpen),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Outlined.Receipt, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
        AsyncImage(
            model = remember(url) { ImageRequest.Builder(context).data(url).size(480).build() }, contentDescription = file,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
        )
    }
}

/** The receipts as a grid of [columns] pictures of the side ratio [aspect]. */
@Composable
private fun ReceiptGrid(files: List<String>, columns: Int, aspect: Float, onOpen: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        files.indices.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { i -> ReceiptThumb(files[i], i, Modifier.weight(1f).aspectRatio(aspect)) { onOpen(i) } }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
