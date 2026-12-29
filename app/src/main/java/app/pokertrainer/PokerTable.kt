package app.pokertrainer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Who sits where. Seats count clockwise from 0. A position is known by how many players act after it before the flop,
 * because that is what decides the range: 0 is the big blind, 1 the small blind and 2 the button.
 */
data class PokerTable(val seats: Int, val me: Int, val dealer: Int) {
    val myPosition get() = position(me)

    fun position(seat: Int): Int {
        val first = if (seats == 2) dealer else dealer + 3
        return seats - 1 - (seat - first).mod(seats)
    }

    fun name(position: Int) = NAMES.getValue(if (seats <= 6) 6 else seats)[position]

    fun nextRound() = copy(dealer = (dealer + 1) % seats)

    /** Takes empty chairs away from the end, or adds them there. */
    fun resize(count: Int) = PokerTable(count, me.coerceAtMost(count - 1), dealer.coerceAtMost(count - 1))

    companion object {
        val SEATS = 2..9
        private val NAMES = mapOf(
            6 to "BB SB BTN CO MP UTG",
            7 to "BB SB BTN CO HJ LJ UTG",
            8 to "BB SB BTN CO HJ LJ UTG1 UTG",
            9 to "BB SB BTN CO HJ LJ UTG2 UTG1 UTG",
        ).mapValues { it.value.split(" ") }
    }
}

private val Felt = Color(0xFF1F6B4F)
private val Rail = Color(0xFF5B3A29)
private val SeatSize = 48.dp

/** A table seen from above. Tapping a seat makes it yours, or gives it the dealer button. */
@Composable
fun TableView(table: PokerTable, raiser: Int?, onChange: (PokerTable) -> Unit) {
    var placeDealer by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.widthIn(max = 440.dp).fillMaxWidth().height(236.dp), Alignment.Center) {
            val radiusX = (maxWidth - SeatSize) / 2
            val radiusY = (maxHeight - SeatSize) / 2
            val shape = RoundedCornerShape(percent = 50)
            Box(Modifier.fillMaxSize().padding(SeatSize / 2).background(Felt, shape).border(6.dp, Rail, shape))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("You are ${table.name(table.myPosition)}", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Button(
                    { onChange(table.nextRound()) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1A1A1A)),
                ) { Text("Next round") }
            }
            repeat(table.seats) { seat ->
                val angle = PI / 2 + 2 * PI * seat / table.seats
                val x = cos(angle).toFloat()
                val y = sin(angle).toFloat()
                Seat(table, seat, table.position(seat) == raiser, Modifier.offset(radiusX * x, radiusY * y)) {
                    onChange(if (placeDealer) table.copy(dealer = seat) else table.copy(me = seat))
                }
                if (seat == table.dealer) DealerButton(Modifier.offset((radiusX - 34.dp) * x, (radiusY - 34.dp) * y))
            }
        }
        FlowRow(
            Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!placeDealer, { placeDealer = false }, { Text("My seat") })
                FilterChip(placeDealer, { placeDealer = true }, { Text("Dealer") })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ onChange(table.resize(table.seats - 1)) }, enabled = table.seats > PokerTable.SEATS.first) {
                    Icon(painterResource(R.drawable.ic_remove), "Fewer seats")
                }
                Text("${table.seats} seats")
                IconButton({ onChange(table.resize(table.seats + 1)) }, enabled = table.seats < PokerTable.SEATS.last) {
                    Icon(painterResource(R.drawable.ic_add), "More seats")
                }
            }
        }
        Text(
            if (placeDealer) "Tap the seat that has the dealer button." else "Tap the seat you sit in.",
            Modifier.fillMaxWidth(), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun Seat(table: PokerTable, seat: Int, raised: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val mine = seat == table.me
    val name = table.name(table.position(seat))
    val spoken = listOfNotNull(
        "Seat ${seat + 1}", name, "you".takeIf { mine }, "dealer button".takeIf { seat == table.dealer }, "raised".takeIf { raised },
    ).joinToString()
    val color = when {
        mine -> Color(0xFFFBD13E)
        raised -> Play.RAISE.color
        else -> Color(0xFFECEFF1)
    }
    Box(
        modifier.size(SeatSize).clip(CircleShape).background(color)
            .border(if (mine) 3.dp else 1.dp, Color(0xFF1A1A1A), CircleShape)
            .selectable(mine, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = spoken },
        Alignment.Center,
    ) {
        // Sized from the seat, not the system font size, so that the name always fits.
        val size = with(LocalDensity.current) { 13.dp.toSp() }
        Text(name, Modifier.clearAndSetSemantics { }, Color(0xFF1A1A1A), fontSize = size, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun DealerButton(modifier: Modifier) {
    Box(
        modifier.size(20.dp).background(Color.White, CircleShape).border(1.dp, Color.Black, CircleShape).clearAndSetSemantics { },
        Alignment.Center,
    ) {
        Text("D", color = Color.Black, fontSize = with(LocalDensity.current) { 12.dp.toSp() }, fontWeight = FontWeight.Bold)
    }
}
