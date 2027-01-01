# تصميم نموذج المحتوى والموقع (Content / Location)

**الحالة:** ✅ منفذ في Room v6 (الخوارزمية، معاملة الدمج، الفصل، والاختبارات الآلية)، ثم أُضيف لاحقاً Room v7/v8 والتحقق البايتي (`DuplicateDetector.verifyByteIdentical`) وحذف الملف الأصلي (`LibraryRepository.deleteOriginal`)؛ التنبيهات والمعاينة المزدوجة منفذتان في تطبيق القارئ.
**ملاحظة 28 ديسمبر 2026:** مخطط قاعدة البيانات الحالي هو **Room v9** (`BilanPdfDatabase.kt` مع `MIGRATION_8_9` لفهرس البحث FTS5)؛ هذا المستند يصف نموذج v6 التاريخي ويبقى صالحاً لمفهوم `contentKey`.
**التاريخ:** 20 ديسمبر 2026
**المرجع:** تصميم نموذج المحتوى والموقع في BilanPDF.

> **ملاحظة:** أُضيف لاحقاً Room v7 للمفضلة وسجل القراءة (`isFavorite` و`reading_sessions`) وv8 للوسوم، ولا يغيّر ذلك نموذج `contentKey`.

---

## 1. المشكلة الحالية

- كل URI يصبح `DocumentEntity` مستقلاً في `LibraryRepository.addDocument`.
- `DuplicateDetector` يكتشف الملفات المتطابقة ويعرضها، لكنه لا يوحّد سجلاتها.
- تعليق `DocumentEntity` يقول إن عدة مواقع قد تشير إلى مستند واحد، لكن لا يوجد كود ينشئ هذه الحالة.
- النتيجة: الملف نفسه في مجلدين يظهر مرتين، والإشارات والملاحظات تتوزع بين سجلين.

---

## 2. الثوابت المطلوبة

1. **الهوية للمحتوى:** بايتات متطابقة (الحجم + SHA-256) = مستند منطقي واحد.
2. **الموقع مستقل:** حذف URI واحد لا يحذف الآخر ولا ملفه الأصلي.
3. **بيانات القراءة تتبع المحتوى:** عند دمج مستندين، تُنقل الإشارات والتعليقات والملاحظات والتقدم والفهرس إلى السجل الباقي.
4. **لا فقدان صامت:** عند تعارض (نفس الصفحة مفهرسة في السجلين، أو تقدم قراءة مختلف) تُطبق سياسة صريحة موثقة.
5. **الملف المتغير لا يلوّث الهوية:** إذا تغيّر محتوى موقع، يُفصل عن المستند القديم بدل إعادة كتابة هويته.
6. **البيانات اليتيمة لا تُحذف تلقائياً:** المستند الذي فقد كل مواقعه يبقى في القاعدة (مع بيانات قراءته) لكنه لا يظهر في المكتبة.

---

## 3. المخطط — Room v6

### 3.1 تغيير واحد على `documents`

```sql
ALTER TABLE `documents` ADD COLUMN `contentKey` TEXT;
CREATE UNIQUE INDEX `index_documents_contentKey` ON `documents` (`contentKey`);
```

```kotlin
@Entity(
    tableName = "documents",
    indices = [Index(value = ["contentKey"], unique = true)]
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val pageCount: Int? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val contentKey: String? = null
)
```

- `NULL` مسموح ومتكرر في SQLite، لذا المستندات غير المفحوصة لا تتعارض.
- لا يوجد جدول `content_items` منفصل في هذه المرحلة: `documents` هو سجل المحتوى، و`contentKey` هو مفتاحه الطبيعي.
- `location_fingerprints` تبقى مفتاحها `locationId`، وتوفر الحجم والبصمة والإصدار.

### 3.2 مفتاح المحتوى

```text
contentKey = "v<algorithmVersion>:<sizeBytes>:<sha256>"
```

- يدخل إصدار الخوارزمية حتى لا تختلط نتائج قديمة بجديدة.
- تغيير `ALGORITHM_VERSION` يجعل كل الكاش قديماً ويعيد الفحص.

---

## 4. خوارزمية الربط

```kotlin
suspend fun link(locationId: Long, contentKey: String, now: Long) {
    val location = dao.locationById(locationId) ?: return
    val current = dao.documentById(location.documentId) ?: return
    val other = dao.documentByContentKey(contentKey, excludeId = current.id)

    // 1) الملف تغيّر عن محتوى مستنده: افصل الموقع.
    if (current.contentKey != null && current.contentKey != contentKey) {
        if (other != null) {
            dao.moveLocation(location.id, other.id)
        } else {
            dao.createDocumentForLocation(
                locationId = location.id,
                title = DocumentTitle.from(location.displayName),
                contentKey = contentKey,
                now = now
            )
        }
        return
    }

    // 2) لا يوجد مستند آخر بهذا المحتوى: ثبّت المفتاح.
    if (other == null) {
        if (current.contentKey != contentKey) {
            dao.setContentKey(current.id, contentKey, now)
        }
        return
    }

    // 3) دمج: السجل الأقدم (id الأصغر) يبقى.
    val survivor = if (current.id < other.id) current else other
    val duplicate = if (survivor.id == current.id) other else current
    dao.mergeDocuments(survivor.id, duplicate.id, contentKey, now)
}
```

نقاط مهمة:

- تُعاد قراءة `location` من القاعدة داخل الخوارزمية، لأن قائمة المسح في الذاكرة قد تصبح قديمة بعد دمج سابق.
- تُستدعى الخوارزمية أيضاً عند إعادة استخدام بصمة مخزنة، لا عند الفحص الجديد فقط، حتى تُستأنف عمليات الربط التي فشلت.
- أي استثناء في الربط لا يمنع حفظ البصمة؛ يُعاد المحاولة في المسح التالي.

---

## 5. معاملة الدمج

```kotlin
@Transaction
suspend fun mergeDocuments(
    survivorId: Long,
    duplicateId: Long,
    contentKey: String,
    now: Long
) {
    moveLocations(from = duplicateId, to = survivorId)
    moveBookmarks(from = duplicateId, to = survivorId)
    moveAnnotations(from = duplicateId, to = survivorId)
    moveNotes(from = duplicateId, to = survivorId)

    // التقدم: الأحدث يفوز.
    val survivorProgress = progress(survivorId)
    val duplicateProgress = progress(duplicateId)
    if (duplicateProgress != null &&
        (survivorProgress == null || duplicateProgress.updatedAt > survivorProgress.updatedAt)
    ) {
        deleteProgress(survivorId)
        moveProgress(duplicateId, survivorId)
    } else {
        deleteProgress(duplicateId)
    }

    // النص المفهرس: فهرس السجل الباقي يفوز إن وجد.
    if (textCount(survivorId) == 0) {
        moveText(duplicateId, survivorId)
    } else {
        deleteText(duplicateId)
    }

    // pageCount: لا نستبدل قيمة معروفة بقيمة مجهولة.
    val survivor = documentById(survivorId)
    val duplicate = documentById(duplicateId)
    if (survivor?.pageCount == null && duplicate?.pageCount != null) {
        updatePageCount(survivorId, duplicate.pageCount, now)
    }

    clearContentKey(duplicateId, now)   // مهم: قبل تثبيت المفتاح على الباقي
    setContentKey(survivorId, contentKey, now)
    deleteDocument(duplicateId)
}
```

### 5.1 التعارضات

| الجدول | التعارض الممكن | السياسة |
|---|---|---|
| `document_locations` | لا تعارض (URI فريد عالمياً) | نقل كل الصفوف |
| `bookmarks` | لا | نقل |
| `annotations` | لا (المعرّف UUID فريد) | نقل |
| `private_notes` | لا | نقل |
| `reading_progress` | PK هو `documentId` | الأحدث `updatedAt` يفوز |
| `document_text` | فريد `(documentId, pageIndex)` | فهرس الباقي يفوز؛ إن لم يوجد ينتقل الآخر |

---

## 6. الفصل عند تغيّر المحتوى

إذا تغيّر ملف:

1. يعاد حساب بصمته (لأن size/mtime تغيّرا أو لأن الكاش قديم).
2. `contentKey` الجديد يختلف عن مفتاح مستنده.
3. ينقل الموقع إلى مستند المطابقة الجديد إن وجد، وإلا ينشأ مستند جديد بعنوان من اسم الملف.
4. المستند القديم يحتفظ بمواقعه الأخرى وبكل بيانات قراءته.
5. إذا لم يتبق للمستند القديم أي موقع، يبقى صف `documents` (يتيم) ولا يظهر في المكتبة.

### 6.1 استعلام المكتبة

```sql
SELECT * FROM documents
WHERE EXISTS (
    SELECT 1 FROM document_locations WHERE documentId = documents.id
)
ORDER BY title
```

- `document(documentId)` يبقى قادراً على الوصول إلى اليتيم (لأغراض إعادة الربط مستقبلاً).
- `documentCount()` الحالي يحسب كل الصفوف؛ يجب إما تغييره أو توضيح أنه يشمل اليتامى، وإضافة `visibleDocumentCount()` إن احتاجت الواجهة.

---

## 7. الترحيل والاختبارات

### 7.1 الترحيل

- `MIGRATION_5_6`:
  - `ALTER TABLE documents ADD COLUMN contentKey TEXT`
  - `CREATE UNIQUE INDEX index_documents_contentKey ON documents (contentKey)`
- إضافة `MIGRATION_5_6` إلى `BilanPdfDatabase.build`.
- تحديث `BilanPdfDatabaseMigrationTest` من 1→5 إلى 1→6.

### 7.2 مصفوفة الاختبارات (instrumented)

| الاختبار | المتوقع |
|---|---|
| ملفان متطابقان بعد المسح | مستند واحد بموقعين |
| ملفان متطابقان + إشارات على كليهما | كل الإشارات على السجل الباقي |
| تقدم قراءة على الاثنين | الأحدث `updatedAt` يبقى |
| نص مفهرس على الاثنين | فهرس السجل الباقي يبقى بلا تكرار؛ `DuplicateDetectorTest.mergingKeepsTheSurvivorTextWhenBothDocumentsAreIndexed` يؤكد بقاء نص الباقي وحذف نص المكرر |
| تعليقات ونص على المكرر | تُنقل التعليقات والنص إلى الباقي وتُحذف صفوف المكرر ومستنده؛ يؤكده `mergingMovesAnnotationsAndTextFromTheDuplicate` |
| حذف موقع من مستند بموقعين | المستند وبياناته يبقيان |
| حذف آخر موقع | المستند وبياناته يُحذفان (بعد تأكيد المستخدم) |
| تغيير محتوى ملف مدموج | الموقع يُفصل، والقديم يحتفظ ببياناته |
| ملف تغيّر ثم سكان | لا استثناء Unique constraint |
| ترحيل 1→6 ببيانات سابقة | الصفوف تبقى و`contentKey` = NULL |

### 7.3 اختبارات JVM

- بناء `contentKey` من الحجم والبصمة والإصدار.
- `DocumentTitle.from` (إن نُقلت إلى وحدة مشتركة).

---

## 8. نتيجة التنفيذ

- نُفذت `ContentKey` و`ContentLinker` و`LibraryDao.mergeDocuments`/`createDocumentForLocation`.
- نُفذ `MIGRATION_5_6`؛ ويختبر `BilanPdfDatabaseMigrationTest` الحالي الترحيل 1→9 (بما في ذلك 1→8 للمفضلة/السجل/الوسوم ثم 8→9 لـFTS5) على محاكي 16 KB.
- اختبارات الجهاز الناجحة: دمج ملفين متطابقين، نقل الإشارات والملاحظات والتقدم والتعليقات والنص، فصل الموقع المتغير. يؤكد `DuplicateDetectorTest` نقل التعليقات و`document_text` وحذف صفوف المكرر ومستنده (12/12 اختبارًا على محاكي API 36).
- نُفذ لاحقاً: التحقق البايتي للمرشحين المتطابقين (`DuplicateDetector.verifyByteIdentical`) وحذف الملف الأصلي (`LibraryRepository.deleteOriginal`) في SDK؛ والتنبيه داخل التطبيق عند اكتشاف تطابقات جديدة والمعاينة المزدوجة (الصفحة الأولى لكل موقع جنباً إلى جنب) في تطبيق القارئ.

## 9. قرارات مفتوحة

1. هل يُحذف المستند اليتيم بعد مدة؟ (التوصية: لا تلقائياً.)
2. هل تُعرض المستندات اليتيمة في قسم «ملفات مفقودة» مع reread/relink؟
3. هل الموقع المتغير يُعلَّم `AccessState.CHANGED` إضافة إلى الفصل؟
4. هل يُحتفظ بجدول `content_items` منفصل لاحقاً إذا احتجنا مشاركة المحتوى عبر تطبيقات/قواعد؟
5. سياسة عرض المستند الذي له عدة مواقع في المكتبة: بطاقة واحدة أم بطاقة لكل موقع مع شارة؟
