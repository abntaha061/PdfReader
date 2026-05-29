package com.example

import android.app.Application
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.data.PDFDatabase
import com.example.data.PDFHistory
import com.example.data.PDFRepository
import com.example.ui.LocStrings
import com.example.util.PDFProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class PDFViewModel(application: Application) : AndroidViewModel(application) {

    // Language and directions
    private val _isArabic = MutableStateFlow(false)
    val isArabic = _isArabic.asStateFlow()

    // Processing indicator
    private val _isProcessing = MutableStateFlow(false)
    val isProcessing = _isProcessing.asStateFlow()

    // Status messages
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage = _errorMessage.asStateFlow()

    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage = _successMessage.asStateFlow()

    // File Selections State
    private val _selectedPdfUri = MutableStateFlow<Uri?>(null)
    val selectedPdfUri = _selectedPdfUri.asStateFlow()

    private val _selectedPdfUris = MutableStateFlow<List<Uri>>(emptyList())
    val selectedPdfUris = _selectedPdfUris.asStateFlow()

    private val _pdfPageCount = MutableStateFlow(0)
    val pdfPageCount = _pdfPageCount.asStateFlow()

    private val _processedFile = MutableStateFlow<File?>(null)
    val processedFile = _processedFile.asStateFlow()

    private val _processedImages = MutableStateFlow<List<File>>(emptyList())
    val processedImages = _processedImages.asStateFlow()

    // Current open tool tab
    private val _activeTool = MutableStateFlow<String?>(null) // "VIEW", "MERGE", "SPLIT", "COMPRESS", "IMAGE", "ROTATE", "PROTECT", "WATERMARK"
    val activeTool = _activeTool.asStateFlow()

    // List of history operations from Room Database
    private val db: PDFDatabase by lazy {
        Room.databaseBuilder(
            getApplication(),
            PDFDatabase::class.java, "pdf_tools_royal_db"
        ).fallbackToDestructiveMigration().build()
    }

    private val repository: PDFRepository by lazy {
        PDFRepository(db.pdfHistoryDao())
    }

    val historyList: StateFlow<List<PDFHistory>> by lazy {
        repository.allHistory.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    }

    init {
        // Initialize PDFBox
        PDFProcessor.init(application)
    }

    fun setLanguage(arabic: Boolean) {
        viewModelScope.launch {
            _isArabic.value = arabic
            LocStrings.setArabic(arabic)
        }
    }

    fun setActiveTool(tool: String?) {
        _activeTool.value = tool
        _processedFile.value = null
        _processedImages.value = emptyList()
        _errorMessage.value = null
        _successMessage.value = null
        if (tool != "MERGE") {
            // Keep single file if already selected, otherwise wait
        } else {
            // Clear single file when opening merge
            _selectedPdfUri.value = null
            _pdfPageCount.value = 0
        }
    }

    fun selectPdf(uri: Uri?) {
        _selectedPdfUri.value = uri
        _processedFile.value = null
        _processedImages.value = emptyList()
        _errorMessage.value = null
        _successMessage.value = null
        if (uri != null) {
            try {
                getApplication<Application>().contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    val r = android.graphics.pdf.PdfRenderer(pfd)
                    _pdfPageCount.value = r.pageCount
                    r.close()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _pdfPageCount.value = 0
            }
        } else {
            _pdfPageCount.value = 0
        }
    }

    fun selectMultiplePdfs(uris: List<Uri>) {
        _selectedPdfUris.value = uris
        _processedFile.value = null
        _processedImages.value = emptyList()
        _errorMessage.value = null
        _successMessage.value = null
    }

    fun removeSelectedFileFromMerge(uri: Uri) {
        _selectedPdfUris.value = _selectedPdfUris.value.filter { it != uri }
    }

    fun clearNotifications() {
        _errorMessage.value = null
        _successMessage.value = null
    }

    private fun getFileName(uri: Uri): String {
        contextFileResolveName(uri)?.let { return it }
        return "SelectedPDF.pdf"
    }

    private fun contextFileResolveName(uri: Uri): String? {
        var name: String? = null
        try {
            getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && nameIndex >= 0) {
                    name = cursor.getString(nameIndex)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        if (name == null) {
            name = uri.path
            val cut = name?.lastIndexOf('/') ?: -1
            if (cut != -1) {
                name = name?.substring(cut + 1)
            }
        }
        return name
    }

    fun runMerge() {
        val uris = _selectedPdfUris.value
        if (uris.size < 2) {
            _errorMessage.value = if (_isArabic.value) "يرجى تحديد ملفين أو أكثر للدمج" else "Please select at least 2 files to merge"
            return
        }
        executeTask("MERGE", "Merged ${uris.size} PDFs") {
            val destFile = createCacheFile("Merged_Doc", ".pdf")
            val outputName = PDFProcessor.mergePdfs(getApplication(), uris, destFile)
            _processedFile.value = destFile
            outputName
        }
    }

    fun runSplit(range: String) {
        val uri = _selectedPdfUri.value
        if (uri == null) {
            _errorMessage.value = if (_isArabic.value) "يرجى اختيار ملف أولاً" else "Please select a file first"
            return
        }
        executeTask("SPLIT", "Split pages ($range)") {
            val destFile = createCacheFile("Split_Doc", ".pdf")
            val outputName = PDFProcessor.splitPdf(getApplication(), uri, range, destFile)
            _processedFile.value = destFile
            outputName
        }
    }

    fun runCompress(compressionLevel: Float) {
        val uri = _selectedPdfUri.value ?: return
        executeTask("COMPRESS", "Compressed PDF") {
            val destFile = createCacheFile("Compressed_Doc", ".pdf")
            val outputName = PDFProcessor.compressPdf(getApplication(), uri, destFile, compressionLevel)
            _processedFile.value = destFile
            outputName
        }
    }

    fun runToImages() {
        val uri = _selectedPdfUri.value ?: return
        executeTask("IMAGE", "Converted PDF pages to Images") {
            // Put images inside a subdirectory
            val imgDir = File(getApplication<Application>().cacheDir, "exported_images_${System.currentTimeMillis()}")
            if (!imgDir.exists()) imgDir.mkdirs()
            val imageFiles = PDFProcessor.convertPdfToImages(getApplication(), uri, imgDir)
            _processedImages.value = imageFiles
            if (imageFiles.isNotEmpty()) {
                _processedFile.value = imageFiles.first()  // reference first page
            }
            "Page_Images_${imageFiles.size}"
        }
    }

    fun runRotate(degrees: Int) {
        val uri = _selectedPdfUri.value ?: return
        executeTask("ROTATE", "Rotated pages by $degrees°") {
            val destFile = createCacheFile("Rotated_Doc", ".pdf")
            val outputName = PDFProcessor.rotatePdfPages(getApplication(), uri, degrees, destFile)
            _processedFile.value = destFile
            outputName
        }
    }

    fun runPasswordProtect(password: String) {
        val uri = _selectedPdfUri.value
        if (uri == null) {
            _errorMessage.value = if (_isArabic.value) "يرجى اختيار ملف أولاً" else "Please select a file first"
            return
        }
        if (password.isBlank()) {
            _errorMessage.value = if (_isArabic.value) "يرجى إدخال كلمة مرور صالحة" else "Please enter a valid password"
            return
        }
        executeTask("PROTECT", "Password encrypted") {
            val destFile = createCacheFile("Locked_Doc", ".pdf")
            val outputName = PDFProcessor.passwordProtectPdf(getApplication(), uri, password, destFile)
            _processedFile.value = destFile
            outputName
        }
    }

    fun runAddWatermark(text: String, colorHex: String) {
        val uri = _selectedPdfUri.value
        if (uri == null) {
            _errorMessage.value = if (_isArabic.value) "يرجى اختيار ملف أولاً" else "Please select a file first"
            return
        }
        if (text.isBlank()) {
            _errorMessage.value = if (_isArabic.value) "يرجى إدخال نص العلامة المائية" else "Please enter watermark text"
            return
        }
        executeTask("WATERMARK", "Added Watermark \"$text\"") {
            val destFile = createCacheFile("Watermarked_Doc", ".pdf")
            val outputName = PDFProcessor.addWatermarkPdf(getApplication(), uri, text, colorHex, destFile)
            _processedFile.value = destFile
            outputName
        }
    }

    fun deleteHistoryItem(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.delete(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearAll()
        }
    }

    // Boilerplate runner with state management and Room logging
    private fun executeTask(
        opType: String,
        details: String,
        block: suspend () -> String
    ) {
        viewModelScope.launch {
            _isProcessing.value = true
            _errorMessage.value = null
            _successMessage.value = null
            try {
                val outputFileName = withContext(Dispatchers.IO) {
                    block()
                }
                
                // Construct standard display source name
                val srcName = if (opType == "MERGE") {
                    "Documents [${_selectedPdfUris.value.size}]"
                } else {
                    _selectedPdfUri.value?.let { getFileName(it) } ?: "Document"
                }

                // Insert into History database
                val cachePath = _processedFile.value?.absolutePath
                val history = PDFHistory(
                    operationType = opType,
                    fileName = srcName,
                    details = details,
                    filePath = cachePath
                )
                repository.insert(history)

                _successMessage.value = if (_isArabic.value) "تمت العملية بنجاح!" else "Operation successful!"
            } catch (e: Exception) {
                e.printStackTrace()
                _errorMessage.value = if (_isArabic.value) "فشلت العملية: ${e.message}" else "Operation failed: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    private fun createCacheFile(prefix: String, suffix: String): File {
        val dir = File(getApplication<Application>().cacheDir, "processed_pdfs")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${prefix}_${System.currentTimeMillis()}$suffix")
    }

    suspend fun saveFileToStream(uri: Uri, sourceFile: File) = withContext(Dispatchers.IO) {
        try {
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { outStream ->
                sourceFile.inputStream().use { inStream ->
                    inStream.copyTo(outStream)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
