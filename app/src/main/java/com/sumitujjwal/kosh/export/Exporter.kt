package com.sumitujjwal.kosh.export

import com.sumitujjwal.kosh.data.db.TransactionEntity
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Local export formats written through the Storage Access Framework. */
object Exporter {
    private val columns = listOf(
        "id", "timestamp", "date", "amount", "direction", "merchant", "merchantKey", "category",
        "instrument", "bank", "accountLast4", "reference", "source", "status", "linkedRefundId", "note",
    )

    fun toCsv(rows: List<TransactionEntity>): String = buildString {
        append(columns.joinToString(",")).append('\n')
        rows.forEach { t ->
            append(
                listOf(
                    t.id, t.timestamp, Instant.ofEpochMilli(t.timestamp).toString(), "%.2f".format(t.amountPaise / 100.0),
                    t.direction, t.merchantDisplay, t.merchantKey, t.categoryId, t.instrumentType, t.bankName,
                    t.accountLast4, t.referenceId, t.source, t.status, t.linkedRefundId, t.note,
                ).joinToString(",") { csv(it?.toString().orEmpty()) },
            ).append('\n')
        }
    }

    private fun csv(v: String): String =
        if (v.any { it == ',' || it == '"' || it == '\n' }) "\"" + v.replace("\"", "\"\"") + "\"" else v

    fun toJson(rows: List<TransactionEntity>): String {
        val arr = JSONArray()
        rows.forEach { t ->
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("timestamp", t.timestamp)
                    .put("amountPaise", t.amountPaise)
                    .put("direction", t.direction)
                    .put("merchant", t.merchantDisplay ?: JSONObject.NULL)
                    .put("merchantKey", t.merchantKey ?: JSONObject.NULL)
                    .put("category", t.categoryId ?: JSONObject.NULL)
                    .put("instrument", t.instrumentType)
                    .put("bank", t.bankName ?: JSONObject.NULL)
                    .put("accountLast4", t.accountLast4 ?: JSONObject.NULL)
                    .put("reference", t.referenceId ?: JSONObject.NULL)
                    .put("source", t.source)
                    .put("status", t.status)
                    .put("linkedRefundId", t.linkedRefundId ?: JSONObject.NULL)
                    .put("note", t.note ?: JSONObject.NULL),
            )
        }
        return JSONObject().put("app", "Kosh").put("transactions", arr).toString(2)
    }
}
