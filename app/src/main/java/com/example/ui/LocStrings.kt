package com.example.ui

object LocStrings {
    private var isArabic = false

    fun setArabic(arabic: Boolean) {
        isArabic = arabic
    }

    fun isAr(): Boolean = isArabic

    // High fidelity labels in English & Arabic
    val appTitle: String get() = if (isArabic) "ريد PDF" else "RedPDF"
    val subtitle: String get() = if (isArabic) "أدوات PDF احترافية وسريعة" else "Professional PDF Toolkit"
    val languageToggle: String get() = if (isArabic) "English" else "العربية"
    val recentActions: String get() = if (isArabic) "العمليات الأخيرة" else "Recent Operations"
    val clearHistory: String get() = if (isArabic) "مسح السجل" else "Clear History"
    val emptyHistory: String get() = if (isArabic) "لا توجد عمليات سابقة بعد. ابدأ باختيار أداة!" else "No operations completed yet. Pick a tool to start!"
    
    // Tools
    val viewPdf: String get() = if (isArabic) "عرض PDF" else "View PDF"
    val viewPdfDesc: String get() = if (isArabic) "قراءة وتصفح ملفات PDF بوضوح" else "Read and navigate PDF files cleanly"
    
    val mergePdfs: String get() = if (isArabic) "دمج ملفات PDF" else "Merge PDFs"
    val mergePdfsDesc: String get() = if (isArabic) "دمج عدة ملفات في مستند واحد" else "Join multiple files into one document"
    
    val splitPdf: String get() = if (isArabic) "تقسيم PDF" else "Split PDF"
    val splitPdfDesc: String get() = if (isArabic) "استخراج صفحات محددة في ملف جديد" else "Extract specific pages into a new file"
    
    val compressPdf: String get() = if (isArabic) "ضغط PDF" else "Compress PDF"
    val compressPdfDesc: String get() = if (isArabic) "تقليل حجم الملف بجودة ممتازة" else "Reduce file size with excellent quality"
    
    val pdfToImage: String get() = if (isArabic) "PDF إلى صور" else "PDF to Image"
    val pdfToImageDesc: String get() = if (isArabic) "تحويل صفحات المستند إلى صور عالية الدقة" else "Export pages as crisp image files"
    
    val rotatePages: String get() = if (isArabic) "تدوير الصفحات" else "Rotate Pages"
    val rotatePagesDesc: String get() = if (isArabic) "تدوير الصفحات بزوايا مختلفة وحفظها" else "Spin pages 90°, 180°, or 270°"
    
    val passwordProtect: String get() = if (isArabic) "حماية بكلمة مرور" else "Encrypt PDF"
    val passwordProtectDesc: String get() = if (isArabic) "قفل وتشفير ملف PDF بكلمة مرور آمنة" else "Lock and secure PDF with a password"
    
    val addWatermark: String get() = if (isArabic) "إضافة علامة مائية" else "Add Watermark"
    val addWatermarkDesc: String get() = if (isArabic) "كتابة نص مخصص (مسودة، مالي الخ) على الصفحات" else "Overlay custom text on your document"

    // Common Tool Buttons / Labels
    val selectFile: String get() = if (isArabic) "اختر ملف PDF" else "Select PDF File"
    val selectFiles: String get() = if (isArabic) "اختر ملفات PDF" else "Select PDF Files"
    val selectedFilesCount: String get() = if (isArabic) "الملفات المختارة: " else "Selected Files: "
    val operationProgress: String get() = if (isArabic) "جاري المعالجة... يرجى الانتظار" else "Processing operation... please wait."
    val success: String get() = if (isArabic) "تمت العملية بنجاح!" else "Operation successful!"
    val error: String get() = if (isArabic) "خطأ: " else "Error: "
    val share: String get() = if (isArabic) "مشاركة" else "Share"
    val saveToDevice: String get() = if (isArabic) "تصدير الملف" else "Save/Export"
    val cancel: String get() = if (isArabic) "إلغاء" else "Cancel"
    val process: String get() = if (isArabic) "تنفيذ العملية" else "Run Operation"

    // Specific tool inputs
    val splitPagesPrompt: String get() = if (isArabic) "الصفحات المستهدفة (مثال: 1, 2, 4-6)" else "Target pages (e.g., 1, 2, 4-6)"
    val splitPagesHint: String get() = if (isArabic) "اكتب أرقام الصفحات مفصولة بفواصل أو نطاقات" else "Comma separated numbers or hyphens"
    val enterPasswordPrompt: String get() = if (isArabic) "أدخل كلمة مرور قوية لقفل الملف" else "Enter security password to lock document"
    val watermarkTextPrompt: String get() = if (isArabic) "نص العلامة المائية (مثال: سري جداً)" else "Watermark text (e.g., CONFIDENTIAL)"
    val watermarkColorPrompt: String get() = if (isArabic) "لون العلامة المائية" else "Watermark text color"
    val rotationAnglePrompt: String get() = if (isArabic) "زاوية التدوير" else "Rotation Angle"
    val compressionLevelPrompt: String get() = if (isArabic) "مستوى الضغط (دقة الصورة الناتجة)" else "Compression scale (resulting resolution)"

    // Colors
    val colorRed: String get() = if (isArabic) "أحمر" else "Red"
    val colorRedDark: String get() = if (isArabic) "أحمر داكن" else "Dark Red"
    val colorGray: String get() = if (isArabic) "رمادي شبه شفاف" else "Semi-transparent Gray"

    // Help
    val helpSupport: String get() = if (isArabic) "الدعم والمساعدة" else "Help & Support"
    val totalPages: String get() = if (isArabic) "إجمالي الصفحات: " else "Total Pages: "
    val pageNum: String get() = if (isArabic) "الصفحة " else "Page "
}
