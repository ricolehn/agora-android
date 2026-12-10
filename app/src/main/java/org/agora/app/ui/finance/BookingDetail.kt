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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import org.agora.app.ui.components.ConfirmSheet
import org.agora.app.ui.components.LocalContainer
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
 * A booking of the history as a short pull-up sheet with what one needs at a glance: picture, name and amount with the
 * kind and the day, the actions as small round buttons, the receipts as previews that open full screen; the other facts
 * (the day in full, who, how it was booked, the note) fold out under "Details". [canEdit]: those who manage the
 * finances edit it ([onEdit] opens the edit sheet once this one is closed) and delete it - after a confirmation, as in
 * the edit sheet; [onChanged] reloads the history then. [person]: the member of a payment, [onOpenMember] goes to them
 * in the member list. [avatarUid]: the picture of the member or of who issued an expense.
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
    onOpenMember: ((Person) -> Unit)? = null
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
    AgoraSheet(title = f.typeLabel, onDismiss = onDismiss, controller = sheet, header = false) {
        BookingDetails(f, actions, avatarUid, onClose = { sheet.dismiss() })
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

/**
 * Picture, name and amount in the middle with the kind and the day under them, the close button beside them; the
 * actions as small round buttons; the other facts folded under "Details"; the receipts as previews at the foot.
 */
@Composable
private fun BookingDetails(f: BookingFacts, a: BookingActions, avatarUid: String?, onClose: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BookingAvatar(f, avatarUid, 60.dp)
            Text(f.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Agora.colors.heading, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            Text(f.amount, style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp, lineHeight = 36.sp), color = f.amountColor, maxLines = 1)
            Text(listOfNotNull(f.typeLabel, f.dateCompact, stringResource(R.string.standing_order).takeIf { f.tx.isAuto }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        SheetCloseButton(onClose, Modifier.align(Alignment.TopEnd))
    }
    Row(Modifier.fillMaxWidth()) { actionItems(f, a).forEach { SmallAction(it) } }
    DetailsFold(f)
    if (f.receipts.isNotEmpty()) ReceiptStrip(f.receipts, 72.dp, a.openReceipt)
}

/** One action of the details: its sign, name, colour and what it does. */
private class BookingAction(val icon: ImageVector, val label: String, val tint: Color, val enabled: Boolean, val onClick: () -> Unit)

/** The actions offered, in their order: edit, the receipts full screen, the member, copy, delete. */
@Composable
private fun actionItems(f: BookingFacts, a: BookingActions): List<BookingAction> {
    val edit = stringResource(R.string.edit)
    val receipts = stringResource(R.string.receipts)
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
        if (f.receipts.isNotEmpty()) add(BookingAction(Icons.Outlined.Receipt, receipts, warning, true) { a.openReceipt(0) })
        a.openMember?.let { add(BookingAction(Icons.Outlined.Person, member, duty, true, it)) }
        add(BookingAction(Icons.Outlined.ContentCopy, copy, neutral, true, a.copy))
        a.delete?.let { add(BookingAction(Icons.Outlined.DeleteOutline, delete, danger, !a.busy, it)) }
    }
}

/** A small round action with its name below, sharing the row with the others. */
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

/** The other facts - the day in full, who, how it was booked, the note - folded; while folded the note peeks out. */
@Composable
private fun DetailsFold(f: BookingFacts) {
    var open by rememberSaveable(f.tx.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val line = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, line, shape)) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.booking_detail_details), style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading)
            Text(if (open) "" else f.note.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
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
            }
        }
    }
}

/** A fact of the unfolded details, its name small above the value. */
@Composable
private fun FoldFact(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Agora.colors.heading)
    }
}

/** The sheet's round close button, beside the head (the sheet has no header row). */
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

/** The receipts as previews side by side, scrolling when there are many; a tap opens them full screen. */
@Composable
private fun ReceiptStrip(files: List<String>, size: Dp, onOpen: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        files.forEachIndexed { i, file -> ReceiptThumb(file, i, Modifier.size(size)) { onOpen(i) } }
    }
}
