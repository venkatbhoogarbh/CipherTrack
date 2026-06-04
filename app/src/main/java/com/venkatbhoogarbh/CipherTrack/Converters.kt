package com.venkatbhoogarbh.CipherTrack

import androidx.room.TypeConverter

class Converters {
    @TypeConverter
    fun fromCategoryType(value: CategoryType): String {
        return value.name
    }

    @TypeConverter
    fun toCategoryType(value: String): CategoryType {
        return CategoryType.valueOf(value)
    }
}
