package com.venkatbhoogarbh.CipherTrack

import androidx.room.Embedded
import androidx.room.Relation

data class TransactionWithSubTransactions(
    @Embedded val transaction: Transaction,
    @Relation(
        parentColumn = "id",
        entityColumn = "parentId"
    )
    val subTransactions: List<Transaction>
)
