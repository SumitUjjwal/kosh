package com.sumitujjwal.kosh.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "raw_events", indices = [Index(value = ["fingerprint"], unique = true)])
data class RawEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** SMS / NOTIFICATION / MANUAL */
    val source: String,
    val sender: String?,
    val packageName: String?,
    val rawText: String,
    val receivedAt: Long,
    /** PARSED / IGNORED / UNPARSED / DUPLICATE */
    val parseStatus: String,
    /** Stable hash used to make re-processing / backfill idempotent. */
    val fingerprint: String,
)

@Entity(
    tableName = "transactions",
    indices = [Index("timestamp"), Index("referenceId"), Index("status")],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountPaise: Long,
    /** DEBIT / CREDIT */
    val direction: String,
    val merchantDisplay: String?,
    /** Normalized merchant name or VPA. */
    val merchantKey: String?,
    val categoryId: String?,
    /** UPI / CREDIT_CARD / DEBIT_CARD / BANK / CASH */
    val instrumentType: String,
    val accountLast4: String?,
    val bankName: String?,
    /** UTR / RRN / bank reference. */
    val referenceId: String?,
    val timestamp: Long,
    /** SMS / NOTIFICATION / MANUAL */
    val source: String,
    /** AUTO / PENDING_REVIEW / CONFIRMED */
    val status: String,
    val linkedRefundId: Long? = null,
    val note: String? = null,
    val viaUpi: Boolean = false,
    val rawEventId: Long? = null,
    /** True once a review notification (or morning summary) has been posted for it. */
    val reviewNotified: Boolean = false,
    /** True when captured during quiet hours and waiting for the morning summary. */
    val reviewDeferred: Boolean = false,
    /** Soft-delete timestamp (Recycle Bin). Null = active. Permanently purged 30 days later. */
    val deletedAt: Long? = null,
)

@Entity(tableName = "merchant_rules", indices = [Index(value = ["pattern"], unique = true)])
data class MerchantRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** VPA or normalized merchant key. */
    val pattern: String,
    val categoryId: String,
    val displayName: String?,
    val matchCount: Int = 1,
    val createdAt: Long,
)

@Entity(tableName = "parser_templates", indices = [Index(value = ["skeletonRegex"], unique = true)])
data class ParserTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateKey: String,
    val senderPattern: String,
    /** SMS / NOTIFICATION / ANY */
    val source: String,
    val skeletonRegex: String,
    val fieldMap: String,
    /** SHIPPED / DRAFT / ACTIVE */
    val status: String,
    val hitCount: Int = 0,
    val createdAt: Long = 0,
)

/** A user-created spending category. */
@Entity(tableName = "custom_categories", indices = [Index(value = ["name"], unique = true)])
data class CustomCategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** Index into [com.sumitujjwal.kosh.domain.model.CategoryCatalog.palette]. */
    val colorIndex: Int = 0,
    val createdAt: Long,
)
