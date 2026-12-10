package org.agora.app.ui.finance

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Euro
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import org.agora.app.R
import org.agora.app.data.Bookings
import org.agora.app.data.model.Person
import org.agora.app.data.model.Transaction
import org.agora.app.ui.components.AgoraSheet
import org.agora.app.ui.components.ButtonLabel
import org.agora.app.ui.components.CapsLabel
import org.agora.app.ui.components.ConfirmSheet
import org.agora.app.ui.components.InfoGroup
import org.agora.app.ui.components.InfoTile
import org.agora.app.ui.components.LocalContainer
import org.agora.app.ui.components.Pill
import org.agora.app.ui.components.PrimaryButton
import org.agora.app.ui.components.SecondaryButton
import org.agora.app.ui.components.UserAvatar
import org.agora.app.ui.components.rememberActionRunner
import org.agora.app.ui.components.rememberSheetController
import org.agora.app.ui.media.ReceiptViewer
import org.agora.app.ui.theme.Agora
import org.agora.app.util.Dates
import org.agora.app.util.Money

/** What the details show of a booking, worked out once. */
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
        dateLong = date?.let { Dates.long(it, locale) } ?: tx.date,
        dateCompact = date?.let { Dates.compact(it, locale) } ?: tx.date,
        dateShort = Dates.short(tx.date, locale),
        receipts = receiptFiles(tx.receipt)
    )
}

/** How the details are laid out: C as chosen, E to H four more compact ideas to compare. */
internal enum class BookingSheetStyle { C, E, F, G, H }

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
 * A booking of the history with all its details, as a pull-up sheet laid out like a banking app's: picture, name and
 * amount in the middle, the actions as round buttons, the facts as rows and the receipts as a grid that opens them
 * full screen. [canEdit]: those who manage the finances edit it ([onEdit] opens the edit sheet once this one is
 * closed) and delete it - after a confirmation, as in the edit sheet; [onChanged] reloads the history then.
 * [person]: the member of a payment, [onOpenMember] goes to them in the member list. [avatarUid]: the picture of the
 * member or of who issued an expense.
 */
@Composable
internal fun BookingDetailSheet(
    tx: Transaction,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onChanged: () -> Unit,
    onDismiss: () -> Unit,
    person: Person? = null,
    avatarUid: String? = null,
    onOpenMember: ((Person) -> Unit)? = null,
    style: BookingSheetStyle = BookingSheetStyle.C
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
    when (style) {
        BookingSheetStyle.C -> AgoraSheet(title = f.typeLabel, subtitle = f.dateCompact, icon = f.icon, iconTint = f.tint, onDismiss = onDismiss, controller = sheet) {
            BookingDetails(f, actions, avatarUid)
        }
        BookingSheetStyle.E -> AgoraSheet(title = f.typeLabel, subtitle = f.dateCompact, icon = f.icon, iconTint = f.tint, onDismiss = onDismiss, controller = sheet) {
            RowDetails(f, actions, avatarUid)
        }
        BookingSheetStyle.F -> AgoraSheet(title = f.typeLabel, onDismiss = onDismiss, controller = sheet, header = false, actions = { SlipFooter(actions) }) {
            SlipDetails(f, actions, avatarUid, onClose = { sheet.dismiss() })
        }
        BookingSheetStyle.G -> AgoraSheet(title = f.typeLabel, subtitle = f.dateCompact, icon = f.icon, iconTint = f.tint, onDismiss = onDismiss, controller = sheet,
            headerActions = { ToolbarActions(actions) }) {
            ChipDetails(f, actions, avatarUid)
        }
        BookingSheetStyle.H -> AgoraSheet(title = f.typeLabel, onDismiss = onDismiss, controller = sheet, header = false) {
            FoldDetails(f, actions, avatarUid, onClose = { sheet.dismiss() })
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

@Composable
private fun BookingDetails(f: BookingFacts, a: BookingActions, avatarUid: String?) {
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

// ---------- more compact ideas: E to H ----------

/** One action of the details: its sign, name, colour and what it does. */
private class BookingAction(val icon: ImageVector, val label: String, val tint: Color, val enabled: Boolean, val onClick: () -> Unit)

/** The actions offered, in their order: edit, the receipts ([receipts]: as an action too), the member, copy, delete. */
@Composable
private fun actionItems(f: BookingFacts, a: BookingActions, receipts: Boolean): List<BookingAction> {
    val edit = stringResource(R.string.edit)
    val receiptsLabel = stringResource(R.string.receipts)
    val member = stringResource(R.string.booking_detail_member)
    val copy = stringResource(R.string.booking_detail_copy)
    val delete = stringResource(R.string.delete)
    val primary = MaterialTheme.colorScheme.primary
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    val warning = Agora.colors.warning
    val duty = Agora.colors.duty
    val danger = Agora.colors.danger
    return buildList {
        a.edit?.let { add(BookingAction(Icons.Outlined.Edit, edit, primary, !a.busy, it)) }
        if (receipts && f.receipts.isNotEmpty()) add(BookingAction(Icons.Outlined.Receipt, receiptsLabel, warning, true) { a.openReceipt(0) })
        a.openMember?.let { add(BookingAction(Icons.Outlined.Person, member, duty, true, it)) }
        add(BookingAction(Icons.Outlined.ContentCopy, copy, neutral, true, a.copy))
        a.delete?.let { add(BookingAction(Icons.Outlined.DeleteOutline, delete, danger, !a.busy, it)) }
    }
}

/** The amount, a size smaller than in C. */
@Composable
private fun AmountText(f: BookingFacts) =
    Text(f.amount, style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp, lineHeight = 36.sp), color = f.amountColor, maxLines = 1)

/** The kind of the booking (and a standing order), with [date] its day: "Mitgliedsbeitrag · Do., 3. Dez. 2026". */
@Composable
private fun kindLine(f: BookingFacts, date: Boolean) =
    listOfNotNull(f.typeLabel, f.dateCompact.takeIf { date }, stringResource(R.string.standing_order).takeIf { f.tx.isAuto }).joinToString(" · ")

/** The note on a quiet ground. */
@Composable
private fun NoteBox(note: String) {
    Text(
        note, style = MaterialTheme.typography.bodyMedium, color = Agora.colors.heading,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Agora.colors.surfaceAlt).padding(horizontal = 14.dp, vertical = 11.dp)
    )
}

/** The receipts as small pictures side by side, scrolling when there are many. */
@Composable
private fun ReceiptStrip(files: List<String>, size: Dp, onOpen: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        files.forEachIndexed { i, file -> ReceiptThumb(file, i, Modifier.size(size)) { onOpen(i) } }
    }
}

/** The sheet's round close button, for the details that bring their own head. */
@Composable
private fun SheetCloseButton(onClose: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClose, shape = CircleShape, color = Agora.colors.surfaceAlt, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Close, stringResource(R.string.close), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Picture, name and amount in the middle, [below] under them; on the right the close button when the sheet has no header ([onClose]). */
@Composable
private fun CentredHead(f: BookingFacts, avatarUid: String?, size: Dp, below: String?, onClose: (() -> Unit)?) {
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = if (onClose != null) 40.dp else 0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BookingAvatar(f, avatarUid, size)
            Text(f.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Agora.colors.heading, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            AmountText(f)
            if (below != null) Text(below, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (onClose != null) SheetCloseButton(onClose, Modifier.align(Alignment.TopEnd))
    }
}

// E

/** E: the booking as a row like in the history - picture, name and amount -, the note, the receipts small, the actions in one slim bar. */
@Composable
private fun RowDetails(f: BookingFacts, a: BookingActions, avatarUid: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BookingAvatar(f, avatarUid, 52.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(f.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Agora.colors.heading,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(f.whoLabel, stringResource(R.string.standing_order).takeIf { f.tx.isAuto }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Text(f.amount, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold), color = f.amountColor, maxLines = 1)
    }
    f.note?.let { NoteBox(it) }
    if (f.receipts.isNotEmpty()) ReceiptStrip(f.receipts, 64.dp, a.openReceipt)
    ActionBar(actionItems(f, a, receipts = false))
}

/** E: the actions in one slim bar, each a small sign over its name. */
@Composable
private fun ActionBar(items: List<BookingAction>) {
    val shape = RoundedCornerShape(16.dp)
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(Modifier.fillMaxWidth().height(58.dp).clip(shape).background(Agora.colors.surfaceAlt).border(1.dp, line, shape)) {
        items.forEachIndexed { i, item ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 14.dp).background(line))
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable(enabled = item.enabled, onClick = item.onClick),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Icon(item.icon, null, Modifier.size(20.dp), tint = item.tint.copy(alpha = if (item.enabled) 1f else 0.4f))
                Text(item.label, style = MaterialTheme.typography.labelSmall, color = Agora.colors.heading, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

// F

/** F: like a slip - picture, name and amount small in the middle over the kind, the facts as plain rows; the actions wait in the bar at the foot. */
@Composable
private fun SlipDetails(f: BookingFacts, a: BookingActions, avatarUid: String?, onClose: () -> Unit) {
    CentredHead(f, avatarUid, 56.dp, kindLine(f, date = false), onClose)
    Column {
        SlipRow(stringResource(R.string.date), f.dateLong)
        f.note?.let { SlipRow(f.noteLabel, it) }
        if (f.receipts.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.receipts), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f))
                ReceiptStrip(f.receipts, 44.dp, a.openReceipt)
            }
        }
    }
}

/** F: a fact of the slip, its name on the left and the value on the right. */
@Composable
private fun SlipRow(label: String, value: String) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Agora.colors.heading,
            textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 16.dp))
    }
}

/** F: the bar at the foot - edit as the one big button (copy without the right to manage), the rest as signs beside it. */
@Composable
private fun RowScope.SlipFooter(a: BookingActions) {
    val edit = a.edit
    val copy = stringResource(R.string.booking_detail_copy)
    if (edit != null) PrimaryButton(onClick = edit, enabled = !a.busy, modifier = Modifier.weight(1f).height(46.dp)) {
        ButtonLabel(stringResource(R.string.edit), Icons.Outlined.Edit)
    }
    else SecondaryButton(onClick = a.copy, modifier = Modifier.weight(1f).height(46.dp)) { ButtonLabel(copy, Icons.Outlined.ContentCopy) }
    a.openMember?.let { SquareAction(Icons.Outlined.Person, stringResource(R.string.booking_detail_member), Agora.colors.duty, true, it) }
    if (edit != null) SquareAction(Icons.Outlined.ContentCopy, copy, MaterialTheme.colorScheme.onSurfaceVariant, true, a.copy)
    a.delete?.let { SquareAction(Icons.Outlined.DeleteOutline, stringResource(R.string.delete), Agora.colors.danger, !a.busy, it) }
}

/** A square button with only its sign (its name for screen readers). */
@Composable
private fun SquareAction(icon: ImageVector, label: String, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.size(46.dp).clip(shape).background(MaterialTheme.colorScheme.surface).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, label, Modifier.size(21.dp), tint = tint.copy(alpha = if (enabled) 1f else 0.4f)) }
}

// G

/** G: edit, copy and delete as signs in the header, beside the close button. */
@Composable
private fun RowScope.ToolbarActions(a: BookingActions) {
    a.edit?.let { HeaderAction(Icons.Outlined.Edit, stringResource(R.string.edit), MaterialTheme.colorScheme.primary, !a.busy, it) }
    HeaderAction(Icons.Outlined.ContentCopy, stringResource(R.string.booking_detail_copy), MaterialTheme.colorScheme.onSurfaceVariant, true, a.copy)
    a.delete?.let { HeaderAction(Icons.Outlined.DeleteOutline, stringResource(R.string.delete), Agora.colors.danger, !a.busy, it) }
}

/** A round tinted button of the header, as big as the close button. */
@Composable
private fun HeaderAction(icon: ImageVector, label: String, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    Surface(
        onClick = onClick, enabled = enabled, shape = CircleShape, color = tint.copy(alpha = 0.1f).compositeOver(surface),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.22f)), modifier = Modifier.padding(start = 8.dp).size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(18.dp), tint = tint.copy(alpha = if (enabled) 1f else 0.4f)) }
    }
}

/** G: picture, name and amount in the middle, how it was booked and the way to the member as chips, the note and the receipts small. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipDetails(f: BookingFacts, a: BookingActions, avatarUid: String?) {
    CentredHead(f, avatarUid, 60.dp, below = null, onClose = null)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FactChip(Icons.Outlined.Autorenew, stringResource(if (f.tx.isAuto) R.string.standing_order else R.string.booking_detail_single), MaterialTheme.colorScheme.primary)
        a.openMember?.let { FactChip(Icons.Outlined.Person, stringResource(R.string.booking_detail_member), Agora.colors.duty, it) }
    }
    f.note?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
    if (f.receipts.isNotEmpty()) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ReceiptStrip(f.receipts, 72.dp, a.openReceipt) }
}

/** A small tinted chip with its sign; with [onClick] it leads somewhere, a chevron says so. */
@Composable
private fun FactChip(icon: ImageVector, label: String, tint: Color, onClick: (() -> Unit)? = null) {
    val surface = MaterialTheme.colorScheme.surface
    Row(
        Modifier.clip(CircleShape).background(tint.copy(alpha = 0.1f).compositeOver(surface)).border(1.dp, tint.copy(alpha = 0.2f), CircleShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(start = 10.dp, end = if (onClick != null) 6.dp else 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = tint)
        Text(label, style = MaterialTheme.typography.labelLarge, color = Agora.colors.heading, modifier = Modifier.padding(start = 6.dp))
        if (onClick != null) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// H

/** H: what one needs at a glance - picture, name, amount with kind and day, the actions small -, the rest folded under "Details". */
@Composable
private fun FoldDetails(f: BookingFacts, a: BookingActions, avatarUid: String?, onClose: () -> Unit) {
    var open by rememberSaveable(f.tx.id) { mutableStateOf(false) }
    CentredHead(f, avatarUid, 60.dp, kindLine(f, date = true), onClose)
    Row(Modifier.fillMaxWidth()) { actionItems(f, a, receipts = true).forEach { SmallAction(it) } }
    val shape = RoundedCornerShape(16.dp)
    val line = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, line, shape)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.booking_detail_details), style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading)
            val summary = listOfNotNull(f.note, pluralStringResource(R.plurals.booking_detail_receipts, f.receipts.size, f.receipts.size).takeIf { f.receipts.isNotEmpty() })
                .joinToString(" · ")
            Text(if (open) "" else summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
            Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(color = line)
                FoldFact(stringResource(R.string.date), f.dateLong)
                FoldFact(f.whoLabel, f.name)
                FoldFact(stringResource(R.string.booking_detail_booking), stringResource(if (f.tx.isAuto) R.string.standing_order else R.string.booking_detail_single))
                f.note?.let { FoldFact(f.noteLabel, it) }
                if (f.receipts.isNotEmpty()) ReceiptGrid(f.receipts, columns = 3, aspect = 1f, onOpen = a.openReceipt)
            }
        }
    }
}

/** H: a small round action with its name below. */
@Composable
private fun RowScope.SmallAction(item: BookingAction) {
    val surface = MaterialTheme.colorScheme.surface
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(enabled = item.enabled, onClick = item.onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(item.tint.copy(alpha = 0.11f).compositeOver(surface)).border(1.dp, item.tint.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(item.icon, null, Modifier.size(19.dp), tint = item.tint.copy(alpha = if (item.enabled) 1f else 0.4f)) }
        Text(item.label, style = MaterialTheme.typography.labelSmall, color = Agora.colors.heading, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp))
    }
}

/** H: a fact of the unfolded details, its name small above the value. */
@Composable
private fun FoldFact(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Agora.colors.heading)
    }
}
