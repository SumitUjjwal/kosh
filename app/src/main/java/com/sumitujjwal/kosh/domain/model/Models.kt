package com.sumitujjwal.kosh.domain.model

/** Where a raw event / transaction came from. */
enum class EventSource { SMS, NOTIFICATION, MANUAL, IMPORT }

enum class Direction { DEBIT, CREDIT }

/** Funding instrument / payment rail shown on chips. */
enum class InstrumentType { UPI, CREDIT_CARD, DEBIT_CARD, BANK, CASH }

enum class TxnStatus { AUTO, PENDING_REVIEW, CONFIRMED }

enum class ParseStatus { PARSED, IGNORED, UNPARSED, DUPLICATE }

enum class TemplateStatus { SHIPPED, DRAFT, ACTIVE }

/** A message captured from SMS, an email-app notification, or typed in manually. */
data class RawMessage(
    val source: EventSource,
    val sender: String? = null,
    val packageName: String? = null,
    val title: String? = null,
    val text: String,
    val receivedAt: Long,
)

/** Structured result of the parsing engine, before categorization. */
data class ParsedTransaction(
    val amountPaise: Long,
    val direction: Direction,
    val merchantDisplay: String?,
    val merchantKey: String?,
    val instrumentType: InstrumentType,
    val accountLast4: String?,
    val bankName: String?,
    val referenceId: String?,
    val timestamp: Long,
    val viaUpi: Boolean,
    val templateId: String,
    /** True when the counterparty is a masked VPA / QR code we cannot resolve to a name. */
    val counterpartyMasked: Boolean = false,
)
