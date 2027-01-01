package com.sumitujjwal.kosh.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RawEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: RawEventEntity): Long

    @Query("SELECT * FROM raw_events WHERE fingerprint = :fp LIMIT 1")
    suspend fun byFingerprint(fp: String): RawEventEntity?

    @Query("SELECT * FROM raw_events WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): RawEventEntity?

    @Query("UPDATE raw_events SET parseStatus = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query("SELECT COUNT(*) FROM raw_events")
    suspend fun count(): Int

    @Query("SELECT * FROM raw_events ORDER BY receivedAt DESC")
    suspend fun all(): List<RawEventEntity>

    @Query("DELETE FROM raw_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM raw_events WHERE id IN (SELECT rawEventId FROM transactions WHERE deletedAt IS NOT NULL AND rawEventId IS NOT NULL)")
    suspend fun deleteForBinnedTransactions()

    @Query("DELETE FROM raw_events WHERE id IN (SELECT rawEventId FROM transactions WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff AND rawEventId IS NOT NULL)")
    suspend fun deleteForExpiredBinnedTransactions(cutoff: Long)

    @Query("DELETE FROM raw_events WHERE parseStatus IN ('PARSED', 'DUPLICATE') AND id NOT IN (SELECT rawEventId FROM transactions WHERE rawEventId IS NOT NULL)")
    suspend fun deleteOrphanedTransactionEvents()
}

@Dao
interface TransactionDao {
    @Insert
    suspend fun insert(txn: TransactionEntity): Long

    @Update
    suspend fun update(txn: TransactionEntity)

    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL ORDER BY timestamp DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL ORDER BY timestamp DESC, id DESC")
    suspend fun all(): List<TransactionEntity>

    @Query("SELECT * FROM transactions")
    suspend fun allIncludingDeleted(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun byId(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE rawEventId = :rawEventId LIMIT 1")
    suspend fun byRawEventId(rawEventId: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL AND status = 'PENDING_REVIEW' AND direction = 'DEBIT' ORDER BY timestamp DESC")
    fun observePending(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL AND status = 'PENDING_REVIEW' AND direction = 'DEBIT' ORDER BY timestamp DESC")
    suspend fun pending(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE referenceId = :ref")
    suspend fun byReference(ref: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE timestamp BETWEEN :from AND :to")
    suspend fun between(from: Long, to: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL AND timestamp >= :fromInclusive AND timestamp <= :toInclusive ORDER BY timestamp DESC, id DESC")
    suspend fun activeBetween(fromInclusive: Long, toInclusive: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL AND direction = 'DEBIT' AND linkedRefundId IS NULL")
    suspend fun unrefundedDebits(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL AND reviewDeferred = 1 AND reviewNotified = 0 AND status = 'PENDING_REVIEW'")
    suspend fun deferredUnnotified(): List<TransactionEntity>

    @Query("UPDATE transactions SET reviewNotified = 1, reviewDeferred = 0 WHERE id IN (:ids)")
    suspend fun markNotified(ids: List<Long>)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM transactions WHERE deletedAt IS NULL")
    suspend fun count(): Int

    // ---- Recycle Bin ----

    @Query("UPDATE transactions SET deletedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: Long, now: Long): Int

    @Query("UPDATE transactions SET deletedAt = :now WHERE deletedAt IS NULL")
    suspend fun softDeleteAll(now: Long): Int

    @Query("UPDATE transactions SET deletedAt = :now WHERE deletedAt IS NULL AND timestamp >= :fromInclusive AND timestamp <= :toInclusive")
    suspend fun softDeleteBetween(fromInclusive: Long, toInclusive: Long, now: Long): Int

    @Query("UPDATE transactions SET deletedAt = NULL WHERE id = :id")
    suspend fun restore(id: Long)

    @Query("UPDATE transactions SET deletedAt = NULL WHERE deletedAt IS NOT NULL")
    suspend fun restoreAll()

    @Query("SELECT * FROM transactions WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC, id DESC")
    fun observeDeleted(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE deletedAt IS NOT NULL")
    suspend fun deleted(): List<TransactionEntity>

    @Query("DELETE FROM transactions WHERE id = :id AND deletedAt IS NOT NULL")
    suspend fun deleteForever(id: Long)

    @Query("DELETE FROM transactions WHERE deletedAt IS NOT NULL")
    suspend fun emptyBin(): Int

    @Query("DELETE FROM transactions WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff")
    suspend fun purgeDeletedBefore(cutoff: Long): Int

    @Query("UPDATE transactions SET categoryId = :to WHERE categoryId = :from")
    suspend fun reassignCategory(from: String, to: String)
}

@Dao
interface CustomCategoryDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CustomCategoryEntity)

    @Query("SELECT * FROM custom_categories ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<CustomCategoryEntity>>

    @Query("SELECT * FROM custom_categories ORDER BY createdAt ASC")
    suspend fun all(): List<CustomCategoryEntity>

    @Query("SELECT * FROM custom_categories WHERE id = :id")
    suspend fun byId(id: String): CustomCategoryEntity?

    @Query("DELETE FROM custom_categories WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface MerchantRuleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: MerchantRuleEntity): Long

    @Query("SELECT * FROM merchant_rules WHERE pattern = :pattern LIMIT 1")
    suspend fun byPattern(pattern: String): MerchantRuleEntity?

    @Query("SELECT * FROM merchant_rules ORDER BY matchCount DESC, createdAt DESC")
    fun observeAll(): Flow<List<MerchantRuleEntity>>

    @Query("SELECT * FROM merchant_rules")
    suspend fun all(): List<MerchantRuleEntity>

    @Query("DELETE FROM merchant_rules WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ParserTemplateDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(template: ParserTemplateEntity): Long

    @Query("SELECT * FROM parser_templates WHERE skeletonRegex = :skeleton LIMIT 1")
    suspend fun bySkeleton(skeleton: String): ParserTemplateEntity?

    @Query("SELECT * FROM parser_templates WHERE templateKey = :key LIMIT 1")
    suspend fun byKey(key: String): ParserTemplateEntity?

    @Query("UPDATE parser_templates SET hitCount = hitCount + 1 WHERE templateKey = :key")
    suspend fun incrementHit(key: String)

    @Query("UPDATE parser_templates SET hitCount = hitCount + 1, status = CASE WHEN hitCount + 1 >= 3 AND status = 'DRAFT' THEN 'ACTIVE' ELSE status END WHERE skeletonRegex = :skeleton")
    suspend fun incrementSkeletonHit(skeleton: String)

    @Query("SELECT * FROM parser_templates ORDER BY status, hitCount DESC")
    fun observeAll(): Flow<List<ParserTemplateEntity>>

    @Query("SELECT * FROM parser_templates")
    suspend fun all(): List<ParserTemplateEntity>
}
