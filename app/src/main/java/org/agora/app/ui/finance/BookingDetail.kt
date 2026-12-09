package org.agora.app.ui.finance

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Euro
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Receipt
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import org.agora.app.ui.components.CapsLabel
import org.agora.app.ui.components.ConfirmSheet
import org.agora.app.ui.components.InfoGroup
import org.agora.app.ui.components.InfoTile
import org.agora.app.ui.components.LocalContainer
import org.agora.app.ui.components.Pill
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
    AgoraSheet(title = f.typeLabel, subtitle = f.dateCompact, icon = f.icon, iconTint = f.tint, onDismiss = onDismiss, controller = sheet) {
        BookingDetails(f, actions, avatarUid)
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
