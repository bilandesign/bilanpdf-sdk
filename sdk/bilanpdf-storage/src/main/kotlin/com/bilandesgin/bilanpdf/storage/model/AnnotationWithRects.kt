package com.bilandesgin.bilanpdf.storage.model

import com.bilandesgin.bilanpdf.storage.db.entity.AnnotationEntity

data class AnnotationWithRects(
    val annotation: AnnotationEntity,
    val rects: List<NormalizedRect>
)
