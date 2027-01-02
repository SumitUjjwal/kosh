package com.sumitujjwal.kosh.domain.parser

import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.EventSource
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.model.ParsedTransaction
import com.sumitujjwal.kosh.domain.model.RawMessage
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Fully offline transaction parser for Indian bank / UPI SMS and email alerts.
 *
 * Pipeline:
 *  1. Normalise whitespace (email bodies arrive with newlines / table spacing).
 *  2. Reject non-transaction messages (OTP, promos, payment requests, failures, balance-only).
 *  3. Try shipped [ParserTemplate]s in order (HDFC, slice, BoB, ICICI, SBI, Axis, Kotak).
 *  4. Fall back to [GenericHeuristicParser] for unseen formats.
 *  5. Enrich missing fields (bank, instrument, UPI flag, date) from the whole message.
 */
object TransactionParser {

    val zone: ZoneId = ZoneId.of("Asia/Kolkata")

    fun parse(message: RawMessage): ParsedTransaction? {
        val body = normalize(listOfNotNull(message.title, message.text).joinToString(" "))
        if (body.isBlank()) return null
        if (NonTransactionFilter.isNonTransaction(body)) return null

        val hit = ShippedTemplates.all.firstNotNullOfOrNull { t ->
            t.regex.find(body)?.let { t to it }
        }
        val parsed = if (hit != null) {
            fromTemplate(hit.first, hit.second, body, message)
        } else {
            GenericHeuristicParser.parse(body, message)
        } ?: return null

        return enrich(parsed, body, message)
    }

    fun normalize(text: String): String =
        text.replace('\u00A0', ' ').replace('\u200B', ' ').replace(Regex("\\s+"), " ").trim()

    private fun fromTemplate(
        t: ParserTemplate,
        m: MatchResult,
        body: String,
        message: RawMessage,
    ): ParsedTransaction? {
        fun g(name: String): String? = t.groups[name]?.let { idx ->
            runCatching { m.groups[idx]?.value }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        }
        val amount = g("amt")?.let(::parseAmountPaise) ?: return null
        val direction = t.direction ?: detectDirection(body) ?: return null
        val vpa = g("vpa")?.trim()
        val merchantName = g("merchant")?.let(::cleanMerchant)
        val merchant = merchantName ?: vpa
        val acct = g("acct")?.let(::last4)
        val ref = g("ref")?.trim()?.trimEnd('.', ',')
        val parsedTs = g("date")?.let { parseDate(it, message.receivedAt) }
        val ts = if (parsedTs != null && isSaneTimestamp(parsedTs, message)) parsedTs else message.receivedAt
        return ParsedTransaction(
            amountPaise = amount,
            direction = direction,
            merchantDisplay = merchant,
            merchantKey = merchantKey(vpa ?: merchantName),
            instrumentType = t.instrument ?: InstrumentType.BANK,
            accountLast4 = acct,
            bankName = t.bank ?: detectBank(body, message.sender),
            referenceId = ref,
            timestamp = ts,
            viaUpi = t.viaUpi || body.contains("UPI", ignoreCase = true),
            templateId = t.id,
            counterpartyMasked = isMaskedVpa(vpa),
        )
    }

    private fun enrich(p: ParsedTransaction, body: String, message: RawMessage): ParsedTransaction {
        val bank = p.bankName ?: detectBank(body, message.sender)
        val instrument = detectInstrument(body, p.instrumentType)
        val acct = p.accountLast4 ?: ACCOUNT_ANY.find(body)?.groupValues?.get(1)?.let(::last4)
        val vpa = VPA.find(body)?.value
        val merchant = p.merchantDisplay ?: vpa
        val key = p.merchantKey ?: merchantKey(vpa ?: merchant)
        return p.copy(
            bankName = bank,
            instrumentType = instrument,
            accountLast4 = acct,
            merchantDisplay = merchant,
            merchantKey = key,
            viaUpi = p.viaUpi || body.contains("UPI", true) || vpa != null,
            counterpartyMasked = p.counterpartyMasked || (p.merchantDisplay == null && isMaskedVpa(vpa)),
        )
    }

    // ---------------------------------------------------------------- helpers

    val VPA = Regex("[A-Za-z0-9._*\\-]+@[A-Za-z][A-Za-z0-9.\\-]*")

    private val ACCOUNT_ANY = Regex(
        "(?i)(?:a/c|ac|acct|account|card)\\s*(?:no\\.?\\s*)?(?:ending(?:\\s+with)?\\s*)?[:\\-]?\\s*[xX*.]*(\\d{2,6})\\b",
    )

    fun parseAmountPaise(raw: String): Long? {
        val cleaned = raw.replace(",", "").trim()
        val parts = cleaned.split(".")
        val rupees = parts[0].toLongOrNull() ?: return null
        val frac = if (parts.size > 1) parts[1].padEnd(2, '0').take(2).toLongOrNull() ?: 0L else 0L
        return rupees * 100 + frac
    }

    fun last4(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length >= 4) digits.takeLast(4) else digits.ifEmpty { null }
    }

    fun cleanMerchant(raw: String): String =
        raw.trim().trim('.', ',', '-', ':', ';').replace(Regex("\\s+"), " ")

    fun merchantKey(raw: String?): String? =
        raw?.trim()?.lowercase()?.replace(Regex("\\s+"), " ")?.takeIf { it.isNotEmpty() }

    fun isVpa(s: String?): Boolean = s != null && VPA.matches(s.trim())

    /** Masked VPAs such as `*yt8s@pty` or `*******************6533@fbpe` hide the real merchant. */
    fun isMaskedVpa(s: String?): Boolean = s != null && s.contains('*')

    fun detectBank(body: String, sender: String?): String? {
        val hay = (body + " " + (sender ?: "")).uppercase()
        return when {
            hay.contains("HDFC") -> "HDFC Bank"
            Regex("\\bSLICE\\b").containsMatchIn(hay) -> "slice"
            hay.contains("BANK OF BARODA") || Regex("-\\s*BOB\\b").containsMatchIn(hay) ||
                Regex("\\bBOB[A-Z]*\\b").containsMatchIn(sender?.uppercase() ?: "") -> "Bank of Baroda"
            hay.contains("ICICI") -> "ICICI Bank"
            Regex("\\bSBI\\b").containsMatchIn(hay) || hay.contains("STATE BANK") -> "SBI"
            hay.contains("AXIS") -> "Axis Bank"
            hay.contains("KOTAK") -> "Kotak Mahindra Bank"
            hay.contains("INDUSIND") -> "IndusInd Bank"
            hay.contains("YES BANK") -> "Yes Bank"
            hay.contains("IDFC") -> "IDFC FIRST Bank"
            hay.contains("FEDERAL") -> "Federal Bank"
            hay.contains("CANARA") -> "Canara Bank"
            hay.contains("PNB") || hay.contains("PUNJAB NATIONAL") -> "PNB"
            hay.contains("UNION BANK") -> "Union Bank"
            else -> null
        }
    }

    fun detectInstrument(body: String, fallback: InstrumentType): InstrumentType {
        val b = body.lowercase()
        return when {
            b.contains("credit card") || Regex("\\bcc\\s*\\d").containsMatchIn(b) -> InstrumentType.CREDIT_CARD
            b.contains("debit card") -> InstrumentType.DEBIT_CARD
            fallback != InstrumentType.BANK -> fallback
            Regex("\\bcard\\b").containsMatchIn(b) -> InstrumentType.CREDIT_CARD
            b.contains("upi") || VPA.containsMatchIn(body) -> InstrumentType.UPI
            else -> fallback
        }
    }

    private val DEBIT_WORDS = Regex("(?i)\\b(debited|debit|dr\\.?|sent|spent|paid|withdrawn|purchase|txn|deducted)\\b")
    private val CREDIT_WORDS = Regex("(?i)\\b(credited|received|refund(?:ed)?|deposited|cashback)\\b")

    fun detectDirection(body: String): Direction? {
        val debit = DEBIT_WORDS.find(body)?.range?.first
        // "Cr. to <merchant>" describes the counterparty, not money coming in.
        val credit = CREDIT_WORDS.findAll(body).firstOrNull()?.range?.first
            ?: Regex("(?i)\\bcr\\.?(?!\\s*to\\b)").find(body)?.range?.first
        return when {
            debit != null && credit != null -> if (debit < credit) Direction.DEBIT else Direction.CREDIT
            debit != null -> Direction.DEBIT
            credit != null -> Direction.CREDIT
            else -> null
        }
    }

    // ---------------------------------------------------------------- dates

    private val MONTHS = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )

    /**
     * Parses the date formats seen in Indian bank alerts:
     * `28-12`, `27-12-26`, `04-Dec-26`, `28-December-2026`, `05-08-2026 14:56:51`,
     * `2026:12:26 12:51:59`, `2026-12-26`, `28/12/2026`, optional `AM`/`PM` after the time.
     * Missing years use the received year. A 12-hour stamp with no AM/PM is resolved against
     * [receivedAt] when the parsed day is within about one day of the message.
     */
    /**
     * Real-time bank SMS alerts arrive within seconds/minutes of the transaction.
     * Rejects bogus parsed dates (e.g. from helplines, due dates, or flipped formats) that are
     * far away from the SMS arrival time.
     */
    fun isSaneTimestamp(parsedMs: Long, message: RawMessage, maxDriftDays: Long = 14L): Boolean {
        if (message.source != EventSource.SMS) return true
        return abs(parsedMs - message.receivedAt) <= maxDriftDays * 24L * 60 * 60 * 1000
    }

    /** Optional AM/PM (any case, optional space, also `a.m.` / `p.m.`) after a clock time. */
    internal const val AMPM_SUFFIX = "(?:\\s*[AaPp]\\.?[Mm]\\.?)?"

    private val TIME_WITH_OPTIONAL_AMPM =
        Regex("(\\d{1,2}):(\\d{2})(?::(\\d{2}))?$AMPM_SUFFIX\\s*$")

    fun parseDate(raw: String, receivedAt: Long): Long? {
        val s = raw.trim()
        val received = Instant.ofEpochMilli(receivedAt).atZone(zone)
        val receivedDate = received.toLocalDate()
        val time = TIME_WITH_OPTIONAL_AMPM.find(s.substringAfter(' ', s))
        var day: Int? = null
        var month: Int? = null
        var year: Int? = null
        var numericMonth = false

        Regex("^(\\d{4})[:\\-/](\\d{1,2})[:\\-/](\\d{1,2})").find(s)?.let {
            year = it.groupValues[1].toInt(); month = it.groupValues[2].toInt(); day = it.groupValues[3].toInt()
        } ?: Regex("^(\\d{1,2})[\\-/\\s]?([A-Za-z]{3,9})(?:[\\-/\\s]?(\\d{2,4}))?").find(s)?.let {
            day = it.groupValues[1].toInt()
            month = MONTHS[it.groupValues[2].take(3).lowercase()]
            year = it.groupValues[3].takeIf { y -> y.isNotEmpty() }?.toInt()?.let { y -> if (y < 100) 2000 + y else y }
        } ?: Regex("^(\\d{1,2})[\\-/\\s](\\d{1,2})(?:[\\-/\\s](\\d{2,4}))?").find(s)?.let {
            day = it.groupValues[1].toInt()
            month = it.groupValues[2].toInt()
            numericMonth = true
            year = it.groupValues[3].takeIf { y -> y.isNotEmpty() }?.toInt()?.let { y -> if (y < 100) 2000 + y else y }
        }
        val d = day ?: return null
        val mo = month ?: return null

        fun buildDate(dd: Int, mm: Int): LocalDate? = runCatching {
            var y = year ?: received.year
            var dt = LocalDate.of(y, mm, dd)
            // "On 28-12" received on 02-01: the transaction belongs to the previous year.
            if (year == null && dt.isAfter(receivedDate.plusDays(2))) {
                y -= 1
                dt = LocalDate.of(y, mm, dd)
            }
            dt
        }.getOrNull()

        var date = buildDate(d, mo)
        // Disambiguate numeric dates like "12-11-26" (MM-dd-yy on Dec 11 vs dd-MM-yy on Nov 12)
        // using the message's received date so December transactions don't drift into November.
        if (numericMonth && d <= 12 && mo <= 12 && d != mo) {
            val alt = buildDate(mo, d)
            if (alt != null) {
                val primaryDrift = date?.let { abs(ChronoUnit.DAYS.between(it, receivedDate)) } ?: Long.MAX_VALUE
                val altDrift = abs(ChronoUnit.DAYS.between(alt, receivedDate))
                if (primaryDrift > 7 && altDrift <= 3) {
                    date = alt
                }
            }
        }
        val resolved = date ?: return null
        return try {
            val lt = if (time != null) {
                resolveClockTime(
                    hour = time.groupValues[1].toInt(),
                    minute = time.groupValues[2].toInt(),
                    second = time.groupValues[3].ifEmpty { "0" }.toInt(),
                    ampmRaw = time.value,
                    date = resolved,
                    received = received,
                )
            } else if (resolved == receivedDate) {
                received.toLocalTime()
            } else {
                LocalTime.NOON
            }
            LocalDateTime.of(resolved, lt).atZone(zone).toInstant().toEpochMilli()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Builds a [LocalTime] from a parsed clock. Explicit AM/PM is converted to 24-hour
     * (12 AM = 00, 12 PM = 12). Hours 0 and 13..23 stay as-is. Hours 1..12 with no AM/PM
     * pick `h` or `h+12` (12 → 12 or 0) whichever is closer to [received], but only when
     * [date] is the same day as or within one day of the received date.
     */
    internal fun resolveClockTime(
        hour: Int,
        minute: Int,
        second: Int,
        ampmRaw: String,
        date: LocalDate,
        received: java.time.ZonedDateTime,
    ): LocalTime {
        val ampm = AMPM_TOKEN.find(ampmRaw)?.value
        if (ampm != null && hour in 1..12) {
            val pm = ampm.contains('p', ignoreCase = true)
            val h24 = when {
                pm && hour < 12 -> hour + 12
                !pm && hour == 12 -> 0
                else -> hour
            }
            return LocalTime.of(h24, minute, second)
        }
        if (hour == 0 || hour in 13..23 || hour !in 1..12) {
            return LocalTime.of(hour, minute, second)
        }
        val as24 = hour
        val flipped = if (hour == 12) 0 else hour + 12
        val dayDrift = abs(ChronoUnit.DAYS.between(date, received.toLocalDate()))
        if (dayDrift > 1) {
            return LocalTime.of(as24, minute, second)
        }
        val asIs = LocalDateTime.of(date, LocalTime.of(as24, minute, second)).atZone(zone).toInstant().toEpochMilli()
        val alt = LocalDateTime.of(date, LocalTime.of(flipped, minute, second)).atZone(zone).toInstant().toEpochMilli()
        val receivedMs = received.toInstant().toEpochMilli()
        val chosen = if (abs(alt - receivedMs) < abs(asIs - receivedMs)) flipped else as24
        return LocalTime.of(chosen, minute, second)
    }

    private val AMPM_TOKEN = Regex("(?i)[ap]\\.?m\\.?")

    @Suppress("unused")
    private val keepFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH)
}
