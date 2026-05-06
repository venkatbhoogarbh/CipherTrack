package com.venkatbhoogarbh.CipherTrack

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transactions")
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    var date: String,
    var title: String,
    var description: String,
    var amount: Double,
    var type: String
)