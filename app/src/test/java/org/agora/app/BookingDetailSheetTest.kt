package org.agora.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.allowHardware
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.agora.app.data.local.ThemeMode
import org.agora.app.data.model.Person
import org.agora.app.data.model.StandingOrder
import org.agora.app.data.model.StatusMeta
import org.agora.app.data.model.Transaction
import org.agora.app.ui.components.LocalPictureVersions
import org.agora.app.ui.components.ProvideAppLocals
import org.agora.app.ui.finance.BookingDetailSheet
import org.agora.app.ui.finance.BookingDetailStyle
import org.agora.app.ui.finance.relatedBookings
import org.agora.app.ui.theme.AgoraTheme
import org.agora.app.util.Money
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.util.Random

/**
 * The details of a booking of the history (BookingDetail.kt) in the four proposed layouts, for a payment, an expense
 * with receipts and a donation: each shows the booking and its actions, the timeline opens another booking in its
 * place, a receipt opens full screen, and they draw in the light and the dark theme. With -PscreenshotsOut=<dir> the
 * drawings are also saved there as pictures.
 */
@OptIn(DelicateCoilApi::class, ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "de-w411dp-h914dp-xhdpi")
class BookingDetailSheetTest {
    @get:Rule val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val out = System.getProperty("agora.screenshots.out").orEmpty()
    private val server = FakeServer()
    private var theme by mutableStateOf(ThemeMode.LIGHT)
    private var style by mutableStateOf(BookingDetailStyle.Receipt)
    private var shown by mutableStateOf<Transaction?>(null)
    private var edits = 0

    @Before
    fun serve() {
        RECEIPTS.forEach { (file, shop) -> server.onBytes("GET", "/api/receipts/$file") { "image/png" to receiptPicture(file, shop) } }
    }

    @After
    fun stop() = server.close()

    private var started = false

    /** Opens the details of [tx] (afresh, when another sheet was open). */
    private fun show(tx: Transaction) {
        if (started) {
            compose.runOnIdle { shown = null }
            compose.waitForIdle()
            compose.runOnIdle { shown = tx }
            settle()
            return
        }
        started = true
        val container = AppContainer(context).apply {
            api.baseUrl = server.base
            api.token = "token"
        }
        // Like AgoraApplication, but decoded with BitmapFactory into software bitmaps (Robolectric has no ImageDecoder)
        SingletonImageLoader.setUnsafe { ctx ->
            coil3.ImageLoader.Builder(ctx).components {
                add(coil3.network.okhttp.OkHttpNetworkFetcherFactory(callFactory = { container.api.http }))
                add(coil3.decode.BitmapFactoryDecoder.Factory())
            }.allowHardware(false).build()
        }
        shown = tx
        compose.setContent {
            AgoraTheme(theme) {
                ProvideAppLocals(container, SnackbarHostState()) {
                    // Nobody has a profile picture: initials, as for most members
                    CompositionLocalProvider(LocalPictureVersions provides emptyMap()) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                        shown?.let { open ->
                            BookingDetailSheet(
                                open, style, canEdit = true, onEdit = { edits++ }, onChanged = {}, onDismiss = {},
                                person = ANNA.takeIf { open.personId == ANNA.id }, history = HISTORY, historyComplete = true,
                                onOpenMember = {}, onOpenBooking = { shown = it }, onStyle = null
                            )
                        }
                    }
                }
            }
        }
        settle()
    }

    /** Lets what loads on its own threads (the receipts) arrive. */
    private fun settle(rounds: Int = 6) = repeat(rounds) {
        Thread.sleep(200)
        compose.waitForIdle()
    }

    /** Saves the whole screen (the sheet is a window of its own) as [name] with -PscreenshotsOut. */
    private fun draw(name: String) {
        settle(3)
        if (out.isNotBlank()) captureScreenRoboImage("$out/$name.png")
    }

    /** Draws the open booking in every layout as [kind]-A to -D. */
    private fun drawEveryStyle(kind: String) = BookingDetailStyle.entries.forEach { s ->
        compose.runOnIdle { style = s }
        settle()
        draw("$kind-${s.letter}")
    }

    @Test
    fun everyLayoutShowsAPayment() {
        show(PAYMENT)
        BookingDetailStyle.entries.forEach { s ->
            compose.runOnIdle { style = s }
            compose.waitForIdle()
            compose.onAllNodesWithText("+ " + Money.format(45.0)).onFirst().assertExists()
            compose.onAllNodesWithText("Anna Muster").onFirst().assertExists()
            compose.onAllNodesWithText("Beitrag Oktober bis Dezember").onFirst().assertExists()
        }
        drawEveryStyle("payment")
        compose.runOnIdle { theme = ThemeMode.DARK }
        drawEveryStyle("payment-dark")
    }

    @Test
    fun everyLayoutShowsAnExpenseWithItsReceipts() {
        show(EXPENSE)
        BookingDetailStyle.entries.forEach { s ->
            compose.runOnIdle { style = s }
            settle(2)
            compose.onAllNodesWithText("- " + Money.format(86.4)).onFirst().assertExists()
            compose.onNodeWithContentDescription("beleg-getraenke.jpg").assertExists()
            compose.onNodeWithContentDescription("beleg-baeckerei.jpg").assertExists()
        }
        drawEveryStyle("expense")
        compose.runOnIdle { theme = ThemeMode.DARK }
        drawEveryStyle("expense-dark")
    }

    @Test
    fun everyLayoutShowsADonation() {
        show(DONATION)
        drawEveryStyle("donation")
        compose.runOnIdle { theme = ThemeMode.DARK }
        drawEveryStyle("donation-dark")
    }

    @Test
    fun aReceiptOpensFullScreen() {
        show(EXPENSE)
        compose.onNodeWithContentDescription("beleg-getraenke.jpg").performScrollTo().performClick()
        settle()
        // The viewer shows the receipt with its name and how many there are
        compose.onNodeWithText("1 / 2").assertExists()
        // Coil fades the receipt in from its first drawing on, which here is the first capture: the second one shows it
        draw("expense-receipt-viewer")
        draw("expense-receipt-viewer")
    }

    @Test
    fun editOpensTheEditSheetAndDeleteAsksFirst() {
        show(EXPENSE)
        compose.onAllNodesWithText("Bearbeiten").onFirst().performClick()
        settle()
        assertEquals(1, edits)
        show(EXPENSE)
        compose.onAllNodesWithText("Löschen").onFirst().performClick()
        settle()
        compose.onNodeWithText("Soll dieser Eintrag wirklich gelöscht werden? Dies kann nicht rückgängig gemacht werden.").assertExists()
        draw("expense-A-delete")
    }

    @Test
    fun theTimelineOpensAnotherBookingInPlace() {
        show(PAYMENT)
        compose.runOnIdle { style = BookingDetailStyle.Timeline }
        settle()
        compose.onNodeWithText("Beitrag Juli bis September").performClick()
        settle()
        assertEquals("p2", shown?.id)
        compose.onAllNodesWithText("Beitrag Juli bis September").onFirst().assertExists()
        compose.onNodeWithText("Diese Buchung").assertExists()
    }

    @Test
    fun relatedBookingsAreTheSamePersonsNewestFirst() {
        assertEquals(listOf("p1", "p2", "p3", "p4", "p5"), relatedBookings(PAYMENT, HISTORY).map { it.id })
        assertEquals(listOf("e1", "e2", "e3"), relatedBookings(EXPENSE, HISTORY).map { it.id })
        // By the name, whatever its case; one that is not in the history (any more) is still among them
        assertEquals(listOf("d9", "d1", "d2"), relatedBookings(DONATION.copy(id = "d9", who = "familie schmidt", date = "2026-12-24"), HISTORY).map { it.id })
    }

    private companion object {
        val ANNA = Person(
            id = "p-anna", uid = "u-anna", name = "Anna Muster", status = "vollverdiener", paidUntil = "2026-12-31",
            statusMeta = StatusMeta(text = "Alles in Ordnung"), monthlyFee = 15.0,
            standingOrders = listOf(StandingOrder(id = "so1", amount = 15.0, startDate = "2025-01-01", note = "Beitrag"))
        )

        val PAYMENT = Transaction(
            id = "p1", type = "pay", who = "Anna Muster", date = "2026-12-03", amount = 45.0, description = "Beitrag Oktober bis Dezember",
            personUid = "u-anna", personId = "p-anna"
        )
        val EXPENSE = Transaction(
            id = "e1", type = "exp", who = "Jonas Weber", date = "2026-11-28", amount = 86.4, description = "Getränke und Snacks fürs Adventscafé",
            receipt = """["beleg-getraenke.jpg","beleg-baeckerei.jpg"]"""
        )
        val DONATION = Transaction(id = "d1", type = "don", who = "Familie Schmidt", date = "2026-12-01", amount = 250.0, description = "Für die Jugendfreizeit 2027")

        val HISTORY = listOf(
            PAYMENT,
            DONATION,
            EXPENSE,
            Transaction(id = "p2", type = "pay", who = "Anna Muster", date = "2026-09-02", amount = 45.0, description = "Beitrag Juli bis September", personUid = "u-anna", personId = "p-anna"),
            Transaction(id = "x1", type = "pay", who = "Peter Klein", date = "2026-08-30", amount = 30.0, description = "Beitrag", personId = "p-peter"),
            Transaction(id = "e2", type = "exp", who = "Jonas Weber", date = "2026-08-14", amount = 32.9, description = "Druckerpatronen fürs Büro"),
            Transaction(id = "p3", type = "pay", who = "Anna Muster", date = "2026-06-01", amount = 15.0, description = "Dauerauftrag", personUid = "u-anna", personId = "p-anna", isAuto = true),
            Transaction(id = "p4", type = "pay", who = "Anna Muster", date = "2026-05-01", amount = 15.0, description = "Dauerauftrag", personUid = "u-anna", personId = "p-anna", isAuto = true),
            Transaction(id = "e3", type = "exp", who = "jonas weber", date = "2026-03-02", amount = 120.0, description = "Blumen für Ostern"),
            Transaction(id = "p5", type = "pay", who = "Anna Muster", date = "2026-04-01", amount = 15.0, description = "Dauerauftrag", personUid = "u-anna", personId = "p-anna", isAuto = true),
            Transaction(id = "d2", type = "don", who = "Familie Schmidt", date = "2025-12-05", amount = 200.0, description = "Weihnachtsspende")
        )

        /** The receipts of the expense and the shop on each. */
        val RECEIPTS = listOf("beleg-getraenke.jpg" to "Getränke Krüger", "beleg-baeckerei.jpg" to "Bäckerei Sonnenschein")

        /** A photographed till receipt of [shop] on a table, a little turned (the same one for the same [file]). */
        fun receiptPicture(file: String, shop: String): ByteArray {
            val width = 600
            val height = 800
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val random = Random(file.hashCode().toLong())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), 0xFF9C8B78.toInt(), 0xFF6B5B4C.toInt(), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = null
            canvas.save()
            canvas.rotate(-5f + random.nextFloat() * 10f, width / 2f, height / 2f)
            val left = 120f
            val top = 70f
            val right = width - 120f
            val bottom = height - 60f
            paint.color = 0x66000000
            canvas.drawRect(left + 10, top + 12, right + 10, bottom + 12, paint)
            paint.color = 0xFFFCFBF7.toInt()
            canvas.drawRect(left, top, right, bottom, paint)
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2B2A28.toInt(); typeface = Typeface.MONOSPACE; textSize = 24f; textAlign = Paint.Align.CENTER }
            text.isFakeBoldText = true
            canvas.drawText(shop.uppercase(), width / 2f, top + 56, text)
            text.isFakeBoldText = false
            text.textSize = 16f
            text.color = 0xFF7A756D.toInt()
            canvas.drawText("Hauptstr. 12 · 28.11.2026", width / 2f, top + 84, text)
            val items = listOf("Apfelschorle 12x" to "13,20", "Mineralwasser 12x" to "7,80", "Kaffee 1kg" to "14,99", "Kekse" to "4,49",
                "Brezeln 20x" to "17,00", "Kuchen" to "18,50", "Servietten" to "3,49", "Pfand" to "6,93")
            text.textSize = 19f
            text.color = 0xFF3D3B37.toInt()
            var y = top + 140
            items.shuffled(random).take(5 + random.nextInt(3)).forEach { (name, price) ->
                text.textAlign = Paint.Align.LEFT
                canvas.drawText(name, left + 26, y, text)
                text.textAlign = Paint.Align.RIGHT
                canvas.drawText(price, right - 26, y, text)
                y += 40
            }
            val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9A958C.toInt(); strokeWidth = 2f; pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f) }
            canvas.drawLine(left + 24, y - 10, right - 24, y - 10, dash)
            text.isFakeBoldText = true
            text.textSize = 23f
            text.textAlign = Paint.Align.LEFT
            canvas.drawText("SUMME", left + 26, y + 30, text)
            text.textAlign = Paint.Align.RIGHT
            canvas.drawText(if (file.contains("getraenke")) "58,40 €" else "28,00 €", right - 26, y + 30, text)
            text.isFakeBoldText = false
            text.textSize = 15f
            text.textAlign = Paint.Align.CENTER
            text.color = 0xFF7A756D.toInt()
            canvas.drawText("Vielen Dank für Ihren Einkauf!", width / 2f, bottom - 40, text)
            canvas.restore()
            return ByteArrayOutputStream().use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                stream.toByteArray()
            }
        }
    }
}
