package com.example.fitnessapp.data

import androidx.room.TypeConverter
import com.example.fitnessapp.domain.StatType
import com.example.fitnessapp.domain.WindowStatus

class FitnessConverters {
    @TypeConverter
    fun fromStatType(value: StatType?): String? = value?.name

    @TypeConverter
    fun toStatType(value: String?): StatType? = value?.let { StatType.valueOf(it) }

    @TypeConverter
    fun fromWindowStatus(value: WindowStatus): String = value.name

    @TypeConverter
    fun toWindowStatus(value: String): WindowStatus = WindowStatus.valueOf(value)
}
