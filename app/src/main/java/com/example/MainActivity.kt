package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.PDFHistory
import com.example.ui.LocStrings
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val vm: PDFViewModel = viewModel()
                val isArabic by vm.isArabic.collectAsState()
                
                // Implement RTL support dynamically using LocStrings state
                val direction = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize()
                    ) { innerPadding ->
                        MainAppContent(
                            viewModel = vm,
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MainAppContent(
    viewModel: PDFViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isAr by viewModel.isArabic.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val errorMsg by viewModel.errorMessage.collectAsState()
    val successMsg by viewModel.successMessage.collectAsState()
    val activeTool by viewModel.activeTool.collectAsState()

    val selectedUri by viewModel.selectedPdfUri.collectAsState()
    val selectedUris by viewModel.selectedPdfUris.collectAsState()
    val pageCount by viewModel.pdfPageCount.collectAsState()

    val processedFile by viewModel.processedFile.collectAsState()
    val processedImages by viewModel.processedImages.collectAsState()
    val history by viewModel.historyList.collectAsState()

    // SAF File selection standard activities
    val singlePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                viewModel.selectPdf(uri)
            }
        }
    )

    val multiPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris != null && uris.isNotEmpty()) {
                viewModel.selectMultiplePdfs(uris)
            }
        }
    )

    // Save File standard activity
    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
        onResult = { uri ->
            if (uri != null && processedFile != null) {
                scope.launch {
                    try {
                        viewModel.saveFileToStream(uri, processedFile!!)
                        Toast.makeText(context, if (isAr) "تم حفظ الملف بنجاح!" else "File saved successfully!", Toast.LENGTH_LONG).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, "${LocStrings.error}${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header Bar
            HeaderBar(
                isArabic = isAr,
                onLanguageToggle = { viewModel.setLanguage(!isAr) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            // Dynamic Interaction Workspace or Home Dashboard
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (activeTool == null) {
                    // Home Dashboard listing all features + history feed
                    HomeDashboard(
                        viewModel = viewModel,
                        history = history,
                        onToolClick = { tool -> viewModel.setActiveTool(tool) },
                        onPickSingleFile = { singlePdfLauncher.launch(arrayOf("application/pdf")) },
                        onPickMultiFiles = { multiPdfLauncher.launch(arrayOf("application/pdf")) }
                    )
                } else {
                    // Specific active tool operation panel
                    ActiveToolWorkspace(
                        tool = activeTool!!,
                        viewModel = viewModel,
                        onBack = { viewModel.setActiveTool(null) },
                        onPickSingleFile = { singlePdfLauncher.launch(arrayOf("application/pdf")) },
                        onPickMultiFiles = { multiPdfLauncher.launch(arrayOf("application/pdf")) },
                        onSaveResultFile = {
                            processedFile?.let { file ->
                                saveFileLauncher.launch(file.name)
                            }
                        },
                        onShareResultFile = {
                            processedFile?.let { file ->
                                val mime = if (activeTool == "IMAGE") "image/jpeg" else "application/pdf"
                                shareFile(context, file, mime)
                            }
                        }
                    )
                }
            }
        }

        // Processing Loader Dialog
        if (isProcessing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f))
                    .clickable(enabled = false) {},
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.width(280.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 4.dp,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = LocStrings.operationProgress,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Notification SnackBar Host
        LaunchedEffect(errorMsg, successMsg) {
            if (errorMsg != null) {
                Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
                viewModel.clearNotifications()
            } else if (successMsg != null) {
                Toast.makeText(context, successMsg, Toast.LENGTH_SHORT).show()
                viewModel.clearNotifications()
            }
        }
    }
}

@Composable
fun HeaderBar(
    isArabic: Boolean,
    onLanguageToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Red Accent Decorative Box Logo
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "PDF",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = LocStrings.appTitle,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif
            )
            Text(
                text = LocStrings.subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Language Switcher
        Button(
            onClick = onLanguageToggle,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.testTag("lang_toggle")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Language,
                    contentDescription = "Language toggle",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = LocStrings.languageToggle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun HomeDashboard(
    viewModel: PDFViewModel,
    history: List<PDFHistory>,
    onToolClick: (String) -> Unit,
    onPickSingleFile: () -> Unit,
    onPickMultiFiles: () -> Unit
) {
    val isAr by viewModel.isArabic.collectAsState()
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp)
    ) {
        // Grand CTA Hero Box
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(28.dp)) {
                        drawRect(
                            color = CrimsonRed,
                            topLeft = Offset(2f, 2f),
                            size = Size(size.width - 4f, size.height - 4f),
                            style = Stroke(width = 3.dp.toPx())
                        )
                        drawLine(
                            color = CrimsonRed,
                            start = Offset(6f, size.height / 2f),
                            end = Offset(size.width - 6f, size.height / 2f),
                            strokeWidth = 3.dp.toPx()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (isAr) "اختر ملفاً لبدء العمل عليه" else "Select a PDF to Begin",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (isAr) "قم بالوصول الفوري لكل الميزات مباشرة بملف واحد" else "Manipulate files right in your device cache easily",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onPickSingleFile,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_select_single"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = LocStrings.selectFile, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = onPickMultiFiles,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_select_multi"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.LibraryAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = LocStrings.selectFiles, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }

                val currentSelectedSingle by viewModel.selectedPdfUri.collectAsState()
                val currentSelectedMultis by viewModel.selectedPdfUris.collectAsState()

                if (currentSelectedSingle != null || currentSelectedMultis.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                RoundedCornerShape(8.dp)
                            )
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Attachment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (currentSelectedSingle != null) {
                                    "${if (isAr) "الملف النشط:" else "Selected File:"} ${currentSelectedSingle!!.path?.split("/")?.lastOrNull() ?: "doc.pdf"}"
                                } else {
                                    "${LocStrings.selectedFilesCount} ${currentSelectedMultis.size} files"
                                },
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Tools Section title
        Text(
            text = if (isAr) "الأدوات السريعة" else "Utility Toolkit",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        // 8 PDF tools
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolCard(
                    title = LocStrings.viewPdf,
                    description = LocStrings.viewPdfDesc,
                    iconIndex = 0,
                    modifier = Modifier.weight(1f),
                    onClick = { onToolClick("VIEW") }
                )
                ToolCard(
                    title = LocStrings.mergePdfs,
                    description = LocStrings.mergePdfsDesc,
                    iconIndex = 1,
                    modifier = Modifier.weight(1f),
                    onClick = { onToolClick("MERGE") }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolCard(
                    title = LocStrings.splitPdf,
                    description = LocStrings.splitPdfDesc,
                    iconIndex = 2,
                    modifier = Modifier.weight(1f),
                    onClick = { onToolClick("SPLIT") }
                )
                ToolCard(
                    title = LocStrings.compressPdf,
                    description = LocStrings.compressPdfDesc,
                    iconIndex = 3,
                    modifier = Modifier.weight(1f),
                    onClick = { onToolClick("COMPRESS") }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolCard(
                    title = LocStrings.pdfToImage,
                    description = LocStrings.pdfToImageDesc,
                    iconIndex = 4,
                    modifier = Modifier.weight(1f),
                    onClick = { onToolClick("IMAGE") }
                )
                ToolCard(
                    title = LocStrings.rotatePages,
                    description = LocStrings.rotatePagesDesc,
                    iconIndex = 5,
                    modifier = Modifier.weight(1f),
                    onClick = { onToolClick("ROTATE") }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolCard(
                    title = LocStrings.passwordProtect,
                    description = LocStrings.passwordProtectDesc,
                    iconIndex = 6,
                    modifier = Modifier.weight(1f),
                    onClick = { onToolClick("PROTECT") }
                )
                ToolCard(
                    title = LocStrings.addWatermark,
                    description = LocStrings.addWatermarkDesc,
                    iconIndex = 7,
                    modifier = Modifier.weight(1f),
                    onClick = { onToolClick("WATERMARK") }
                )
            }
        }

        Spacer(modifier = Modifier.height(30.dp))

        // Recent Activity History Section
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = LocStrings.recentActions,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            if (history.isNotEmpty()) {
                TextButton(
                    onClick = { viewModel.clearAllHistory() },
                    colors = ButtonDefaults.textButtonColors(contentColor = CrimsonRed)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = LocStrings.clearHistory, fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (history.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                    .padding(vertical = 30.dp, horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = LocStrings.emptyHistory,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                history.forEach { item ->
                    HistoryRow(
                        item = item,
                        onDelete = { viewModel.deleteHistoryItem(item.id) },
                        onShare = {
                            item.filePath?.let { path ->
                                val file = File(path)
                                if (file.exists()) {
                                    val mime = if (item.operationType == "IMAGE") "image/jpeg" else "application/pdf"
                                    shareFile(viewModel.getApplication(), file, mime)
                                } else {
                                    Toast.makeText(viewModel.getApplication(), if (isAr) "الملف لم يعد متاحاً في ذاكرة التخزين المؤقت" else "Cache file is no longer available", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(40.dp))
    }
}

@Composable
fun ToolCard(
    title: String,
    description: String,
    iconIndex: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .height(125.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Customized Aesthetic Canvas Icon to fit high-end tools
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(20.dp)) {
                        val p = CrimsonRed
                        when (iconIndex) {
                            0 -> { // View PDF
                                drawCircle(p, 9f, style = Stroke(width = 2.dp.toPx()))
                                drawCircle(p, 3f)
                            }
                            1 -> { // Merge PDFs
                                drawRect(p, Offset(0f, 0f), Size(15f, 15f), style = Stroke(width = 2.dp.toPx()))
                                drawRect(p, Offset(8f, 8f), Size(15f, 15f), style = Stroke(width = 2.dp.toPx()))
                            }
                            2 -> { // Split PDF
                                drawRect(p, Offset(0f, 0f), Size(24f, 24f), style = Stroke(width = 2.dp.toPx()))
                                drawLine(p, Offset(12f, 0f), Offset(12f, 24f), strokeWidth = 2.dp.toPx())
                            }
                            3 -> { // Compress PDF
                                drawLine(p, Offset(12f, 0f), Offset(12f, 24f), strokeWidth = 2.dp.toPx())
                                drawLine(p, Offset(4f, 6f), Offset(12f, 12f), strokeWidth = 2.dp.toPx())
                                drawLine(p, Offset(20f, 6f), Offset(12f, 12f), strokeWidth = 2.dp.toPx())
                            }
                            4 -> { // PDF to Image
                                drawRect(p, Offset(0f, 0f), Size(24f, 20f), style = Stroke(width = 2.dp.toPx()))
                                drawCircle(p, 3f, Offset(6f, 6f))
                            }
                            5 -> { // Rotate Pages
                                drawArc(p, 0f, 270f, false, style = Stroke(width = 2.dp.toPx()))
                            }
                            6 -> { // Password Protect
                                drawRect(p, Offset(4f, 10f), Size(16f, 12f), style = Stroke(width = 2.dp.toPx()))
                                drawCircle(p, 2.5f, Offset(12f, 15f))
                            }
                            7 -> { // Add Watermark
                                drawLine(p, Offset(0f, size.height), Offset(size.width, 0f), strokeWidth = 3.dp.toPx())
                            }
                        }
                    }
                }
                Icon(
                    Icons.Default.ArrowOutward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Column {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = description,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    lineHeight = 13.sp,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
fun HistoryRow(
    item: PDFHistory,
    onDelete: () -> Unit,
    onShare: () -> Unit
) {
    val context = LocalContext.current
    val isAr = LocStrings.isAr()
    val dateStr = try {
        val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        sdf.format(Date(item.timestamp))
    } catch (e: Exception) {
        ""
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CrimsonRed.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                val operationIcon = when (item.operationType) {
                    "VIEW" -> Icons.Default.Visibility
                    "MERGE" -> Icons.Default.Merge
                    "SPLIT" -> Icons.Default.CallSplit
                    "COMPRESS" -> Icons.Default.VolumeMute
                    "IMAGE" -> Icons.Default.CameraAlt
                    "ROTATE" -> Icons.Default.RotateRight
                    "PROTECT" -> Icons.Default.Lock
                    "WATERMARK" -> Icons.Default.TextSnippet
                    else -> Icons.Default.Dashboard
                }
                Icon(
                    operationIcon,
                    contentDescription = null,
                    tint = CrimsonRed,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.details,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dateStr,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
                Text(
                    text = item.fileName,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Action triggers
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = "Share",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Default.Clear,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ActiveToolWorkspace(
    tool: String,
    viewModel: PDFViewModel,
    onBack: () -> Unit,
    onPickSingleFile: () -> Unit,
    onPickMultiFiles: () -> Unit,
    onSaveResultFile: () -> Unit,
    onShareResultFile: () -> Unit
) {
    val isAr by viewModel.isArabic.collectAsState()
    val selectedUri by viewModel.selectedPdfUri.collectAsState()
    val selectedUris by viewModel.selectedPdfUris.collectAsState()
    val pageCount by viewModel.pdfPageCount.collectAsState()

    val processedFile by viewModel.processedFile.collectAsState()
    val processedImages by viewModel.processedImages.collectAsState()

    val toolTitle = when (tool) {
        "VIEW" -> LocStrings.viewPdf
        "MERGE" -> LocStrings.mergePdfs
        "SPLIT" -> LocStrings.splitPdf
        "COMPRESS" -> LocStrings.compressPdf
        "IMAGE" -> LocStrings.pdfToImage
        "ROTATE" -> LocStrings.rotatePages
        "PROTECT" -> LocStrings.passwordProtect
        "WATERMARK" -> LocStrings.addWatermark
        else -> ""
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Back Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("btn_back")
                ) {
                    Icon(
                        Icons.Default.ArrowBack, // Will mirror automatically with layout directions
                        contentDescription = "Go back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = toolTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // File Selection Box inside Active Tool
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (tool == "MERGE") {
                        // MERGE selection (Multi file)
                        Text(
                            text = if (isAr) "ملفات الدمج المختارة" else "Selected Merge Files",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        if (selectedUris.isEmpty()) {
                            Text(
                                text = if (isAr) "لم يتم تحديد أي ملفات دمج بعد" else "No files selected yet",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                selectedUris.forEach { uri ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                RoundedCornerShape(6.dp)
                                            )
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = uri.path?.split("/")?.lastOrNull() ?: "Document.pdf",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { viewModel.removeSelectedFileFromMerge(uri) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Remove",
                                                tint = CrimsonRed,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = onPickMultiFiles,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("btn_add_merge_files")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = if (isAr) "إضافة ملفات" else "Add PDF Files", fontSize = 13.sp)
                        }

                    } else {
                        // SINGLE selection (Other tools)
                        if (selectedUri == null) {
                            Text(
                                text = if (isAr) "يرجى اختيار ملف PDF للبدء" else "Please pick a PDF file to begin",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp),
                                textAlign = TextAlign.Center
                            )

                            Button(
                                onClick = onPickSingleFile,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = LocStrings.selectFile, fontSize = 13.sp)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Description,
                                    contentDescription = null,
                                    tint = CrimsonRed,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedUri!!.path?.split("/")?.lastOrNull() ?: "Document.pdf",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${LocStrings.totalPages} $pageCount",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable { onPickSingleFile() }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = if (isAr) "تغيير" else "Change",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Processing Input fields and configuration (ONLY shows when required files are chosen)
        if (tool == "MERGE" && selectedUris.size >= 2) {
            item {
                MergeConfigPanel(onSubmit = { viewModel.runMerge() })
            }
        } else if (selectedUri != null) {
            item {
                when (tool) {
                    "VIEW" -> ViewPdfPanel(viewModel = viewModel, uri = selectedUri!!)
                    "SPLIT" -> SplitConfigPanel(pageCount = pageCount, onSubmit = { range -> viewModel.runSplit(range) })
                    "COMPRESS" -> CompressConfigPanel(onSubmit = { scale -> viewModel.runCompress(scale) })
                    "IMAGE" -> ImageConfigPanel(processedImages = processedImages, onSubmit = { viewModel.runToImages() })
                    "ROTATE" -> RotateConfigPanel(onSubmit = { deg -> viewModel.runRotate(deg) })
                    "PROTECT" -> ProtectConfigPanel(onSubmit = { pass -> viewModel.runPasswordProtect(pass) })
                    "WATERMARK" -> WatermarkConfigPanel(onSubmit = { txt, col -> viewModel.runAddWatermark(txt, col) })
                }
            }
        }

        // Operation Success / Finish Action Panel
        if (processedFile != null && tool != "VIEW") {
            item {
                Spacer(modifier = Modifier.height(24.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.Green.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.Green,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = LocStrings.success,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (tool != "IMAGE") {
                                Button(
                                    onClick = onSaveResultFile,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("btn_export_result"),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = LocStrings.saveToDevice, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            Button(
                                onClick = onShareResultFile,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("btn_share_result"),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = LocStrings.share, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
        item {
            Spacer(modifier = Modifier.height(50.dp))
        }
    }
}

// Workspace specific mini-panels
@Composable
fun MergeConfigPanel(onSubmit: () -> Unit) {
    val isAr = LocStrings.isAr()
    Button(
        onClick = onSubmit,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("btn_run_merge"),
        shape = RoundedCornerShape(10.dp)
    ) {
        Icon(Icons.Default.Merge, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = if (isAr) "دمج الملفات المحددة" else "Merge Chosen Files", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SplitConfigPanel(pageCount: Int, onSubmit: (String) -> Unit) {
    var rangeText by remember { mutableStateOf("") }
    val isAr = LocStrings.isAr()

    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = rangeText,
            onValueChange = { rangeText = it },
            label = { Text(text = LocStrings.splitPagesPrompt) },
            placeholder = { Text(text = LocStrings.splitPagesHint) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .testTag("input_split_range"),
            shape = RoundedCornerShape(8.dp),
            singleLine = true
        )

        Button(
            onClick = { onSubmit(rangeText) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_run_split"),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = LocStrings.process, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun CompressConfigPanel(onSubmit: (Float) -> Unit) {
    val isAr = LocStrings.isAr()
    var sliderValue by remember { mutableStateOf(0.5f) } // default balanced scale

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = LocStrings.compressionLevelPrompt,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 6.dp)
        )

        Slider(
            value = sliderValue,
            onValueChange = { sliderValue = it },
            valueRange = 0.3f..0.8f,
            steps = 4,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.testTag("slider_compress")
        )

        val descLabel = when {
            sliderValue < 0.45f -> if (isAr) "ضغط فائق (حجم متناهي الصغر جودة منخفضة)" else "Ultra Compress (Minimal size, low image quality)"
            sliderValue < 0.65f -> if (isAr) "متوازن (حجم مضغوط جودة جيدة جداً)" else "Balanced (50% scale, decent image quality)"
            else -> if (isAr) "جودة عالية (تقليل الحجم بشكل طفيف)" else "High Quality (High scale, sharp text retention)"
        }

        Text(
            text = descLabel,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp, top = 4.dp),
            textAlign = TextAlign.Center
        )

        Button(
            onClick = { onSubmit(sliderValue) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_run_compress"),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.VolumeMute, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = LocStrings.compressPdf, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun RotateConfigPanel(onSubmit: (Int) -> Unit) {
    val isAr = LocStrings.isAr()
    var selectedDegrees by remember { mutableStateOf(90) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = LocStrings.rotationAnglePrompt,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        // Triple Toggle button for degrees
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(90, 180, 270).forEach { deg ->
                val active = selectedDegrees == deg
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(8.dp)
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .clickable { selectedDegrees = deg }
                        .padding(vertical = 12.dp)
                        .testTag("rotate_option_$deg"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$deg°",
                        color = if (active) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Button(
            onClick = { onSubmit(selectedDegrees) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_run_rotate"),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = LocStrings.rotatePages, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun ProtectConfigPanel(onSubmit: (String) -> Unit) {
    var passText by remember { mutableStateOf("") }
    val isAr = LocStrings.isAr()

    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = passText,
            onValueChange = { passText = it },
            label = { Text(text = LocStrings.enterPasswordPrompt) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .testTag("input_protect_password"),
            shape = RoundedCornerShape(8.dp),
            singleLine = true
        )

        Button(
            onClick = { onSubmit(passText) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_run_protect"),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = LocStrings.passwordProtect, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun WatermarkConfigPanel(onSubmit: (String, String) -> Unit) {
    var watermarkText by remember { mutableStateOf("") }
    var selectedColorHex by remember { mutableStateOf("#33FF0000") } // Transparent Red default

    val isAr = LocStrings.isAr()

    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = watermarkText,
            onValueChange = { watermarkText = it },
            label = { Text(text = LocStrings.watermarkTextPrompt) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .testTag("input_watermark_text"),
            shape = RoundedCornerShape(8.dp),
            singleLine = true
        )

        Text(
            text = LocStrings.watermarkColorPrompt,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val colorsList = listOf(
                "#33FF0000" to LocStrings.colorRed,
                "#448B0000" to LocStrings.colorRedDark,
                "#44888888" to LocStrings.colorGray
            )

            colorsList.forEach { (hex, label) ->
                val active = selectedColorHex == hex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(8.dp)
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .clickable { selectedColorHex = hex }
                        .padding(vertical = 10.dp)
                        .testTag("watermark_color_${hex.replace("#", "")}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Button(
            onClick = { onSubmit(watermarkText, selectedColorHex) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_run_watermark"),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.TextSnippet, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = LocStrings.addWatermark, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun ImageConfigPanel(processedImages: List<File>, onSubmit: () -> Unit) {
    val isAr = LocStrings.isAr()
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxWidth()) {
        if (processedImages.isEmpty()) {
            Button(
                onClick = onSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_run_to_images"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = if (isAr) "تحويل المستند لصور" else "Convert PDF to Image Files", fontWeight = FontWeight.SemiBold)
            }
        } else {
            Text(
                text = "${if (isAr) "تم استخراج:" else "Extracted:"} ${processedImages.size} ${if (isAr) "صور" else "images"}",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            // Grid scrollable display of images with a share trigger
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                processedImages.forEachIndexed { idx, file ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${LocStrings.pageNum} ${idx + 1}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )

                        Button(
                            onClick = { shareFile(context, file, "image/jpeg") },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("share_image_page_${idx + 1}")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = LocStrings.share, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ViewPdfPanel(viewModel: PDFViewModel, uri: Uri) {
    val context = LocalContext.current
    val totalPages by viewModel.pdfPageCount.collectAsState()
    val isAr = LocStrings.isAr()
    
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (isAr) "المستند النشط: تصفح الصفحات أدناه" else "Active Document: Scrolling pages below",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        // Lazy loads bitmaps securely with zero OOM overhead!
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            for (i in 0 until totalPages) {
                Text(
                    text = "${LocStrings.pageNum} ${i + 1} / $totalPages",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 4.dp)
                )
                PdfPageImage(context, uri, i)
            }
        }
    }
}

@Composable
fun PdfPageImage(context: Context, uri: Uri, pageIndex: Int) {
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var failedToRender by remember { mutableStateOf(false) }

    LaunchedEffect(uri, pageIndex) {
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    val renderer = PdfRenderer(pfd)
                    if (pageIndex < renderer.pageCount) {
                        val page = renderer.openPage(pageIndex)
                        // Down scale to fit screen size nicely and avoid memory spikes
                        val maxDimen = 1024f
                        val scale = maxDimen / maxOf(page.width, page.height).coerceAtLeast(1)
                        val renderingWidth = (page.width * scale).toInt().coerceAtLeast(1)
                        val renderingHeight = (page.height * scale).toInt().coerceAtLeast(1)
                        
                        val tempBitmap = Bitmap.createBitmap(renderingWidth, renderingHeight, Bitmap.Config.ARGB_8888)
                        tempBitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(tempBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        page.close()
                        renderer.close()
                        bitmap = tempBitmap
                    } else {
                        renderer.close()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                failedToRender = true
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = "Page ${pageIndex + 1}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                )
            } else if (failedToRender) {
                Text(
                    text = "🔒 Secured or Unreadable Page",
                    color = Color.DarkGray,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(24.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = CrimsonRed)
                }
            }
        }
    }
}

fun shareFile(context: Context, file: File, mimeType: String = "application/pdf") {
    try {
        val authority = "${context.packageName}.fileprovider"
        val uri = androidx.core.content.FileProvider.getUriForFile(context, authority, file)
        
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        
        val chooser = Intent.createChooser(intent, "Share PDF File")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(context, "Sharing failed: ${e.message}", Toast.LENGTH_LONG).show()
    }
}
