package com.bilandesgin.bilanpdf.storage.db

import androidx.room.TypeConverter
import com.bilandesgin.bilanpdf.storage.model.AccessState
import com.bilandesgin.bilanpdf.storage.model.AnnotationType

class Converters {

    @TypeConverter
    fun accessStateToString(value: AccessState): String = value.name

    @TypeConverter
    fun stringToAccessState(value: String): AccessState = AccessState.valueOf(value)

    @TypeConverter
    fun annotationTypeToString(value: AnnotationType): String = value.name

    @TypeConverter
    fun stringToAnnotationType(value: String): AnnotationType = AnnotationType.valueOf(value)
}
