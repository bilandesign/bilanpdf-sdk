package com.bilandesign.bilanpdf.storage.model

import com.bilandesign.bilanpdf.storage.db.entity.AnnotationEntity

data class AnnotationWithRects(
    val annotation: AnnotationEntity,
    val rects: List<NormalizedRect>
)
