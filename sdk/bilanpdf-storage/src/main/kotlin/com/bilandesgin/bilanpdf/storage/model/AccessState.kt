package com.bilandesgin.bilanpdf.storage.model

/** Whether a document location is currently readable. */
enum class AccessState {
    OK,
    MISSING,
    PERMISSION_LOST
}
