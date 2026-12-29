package app.pokertrainer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

data class Score(val right: Int = 0, val total: Int = 0) {
    override fun toString() = if (total == 0) "No answers yet" else "$right of $total right (${right * 100 / total}%)"
}

/** Training scores and missed hands, saved on the device. */
class Progress(context: Context) {
    private val prefs = context.getSharedPreferences("progress", Context.MODE_PRIVATE)

    var scores: Map<String, Score> by mutableStateOf(
        prefs.all.entries.filter { it.key.startsWith(SCORE) }.associate { (key, value) ->
            val (right, total) = (value as String).split("/").map(String::toInt)
            key.removePrefix(SCORE) to Score(right, total)
        },
    )
        private set

    /** Questions answered wrong, until they are answered right. */
    var missed: Set<String> by mutableStateOf(prefs.getStringSet(MISSED, null).orEmpty().toSet())
        private set

    /** A debug setting that marks the right answer before one is picked. */
    var showAnswers by mutableStateOf(prefs.getBoolean(SHOW_ANSWERS, false))
        private set

    fun score(group: String) = scores[group] ?: Score()

    fun record(group: String, right: Boolean, question: String? = null) {
        val old = score(group)
        val new = Score(old.right + if (right) 1 else 0, old.total + 1)
        scores = scores + (group to new)
        if (question != null) missed = if (right) missed - question else missed + question
        prefs.edit {
            putString(SCORE + group, "${new.right}/${new.total}")
            putStringSet(MISSED, missed)
        }
    }

    fun showAnswers(show: Boolean) {
        showAnswers = show
        prefs.edit { putBoolean(SHOW_ANSWERS, show) }
    }

    fun reset() {
        scores = emptyMap()
        missed = emptySet()
        showAnswers = false
        prefs.edit { clear() }
    }

    private companion object {
        const val SCORE = "score:"
        const val MISSED = "missed"
        const val SHOW_ANSWERS = "showAnswers"
    }
}

/** The open question of each drill. Lives in the application, so changing tabs or turning the phone keeps it. */
class Training(private val progress: Progress) {
    var quizKind by mutableStateOf(SpotKind.FIRST_IN)
        private set
    var hand by mutableStateOf(HandQuiz.next(quizKind, progress.missed, null))
        private set
    var handPick: Play? by mutableStateOf(null)
        private set

    var mathKind by mutableStateOf(MathKind.POT_ODDS)
        private set
    var math by mutableStateOf(MathDrill.next(mathKind))
        private set
    var mathPick: Int? by mutableStateOf(null)
        private set

    var flop by mutableStateOf(FlopDrill.next())
        private set
    var flopPick: FlopPlay? by mutableStateOf(null)
        private set

    fun nextHand(kind: SpotKind = quizKind) {
        quizKind = kind
        hand = HandQuiz.next(kind, progress.missed, hand.key)
        handPick = null
    }

    fun answerHand(play: Play) {
        if (handPick != null) return
        handPick = play
        progress.record(handGroup(hand.spot.kind, hand.spot.seat), hand.accepts(play), hand.key)
    }

    fun nextMath(kind: MathKind = mathKind) {
        mathKind = kind
        math = MathDrill.next(kind)
        mathPick = null
    }

    fun answerMath(option: Int) {
        if (mathPick != null) return
        mathPick = option
        progress.record("math:${math.kind}", option == math.answer)
    }

    fun nextFlop() {
        flop = FlopDrill.next()
        flopPick = null
    }

    fun answerFlop(play: FlopPlay) {
        if (flopPick != null) return
        flopPick = play
        progress.record("flop", play == flop.answer)
    }

    companion object {
        fun handGroup(kind: SpotKind, seat: String) = "$kind:$seat"
    }
}
