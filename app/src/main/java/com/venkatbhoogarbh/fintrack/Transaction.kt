package com.venkatbhoogarbh.CipherTrack

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = Transaction::class,
            parentColumns = ["id"],
            childColumns = ["parentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("parentId")]
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    var date: String,
    var title: String,
    var description: String,
    var amount: Double,
    var type: String,
    var parentId: Int? = null
)