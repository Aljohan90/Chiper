package com.example.ui

import android.app.Application
import android.net.Uri
import com.example.crypto.FileCryptoEngine
import com.example.crypto.MetadataCategory
import com.example.crypto.MetadataEngine
import com.example.crypto.SecureMemory
import com.example.data.SafStorageManager
import com.example.data.StorageLocationEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Modular controller delegated from VaultViewModel for Metadata Scanner,
 * Lossless Metadata Scrubber, and Batch Metadata Scraper operations.
 */
class MetadataToolkitDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val toolkitState: MutableStateFlow<ToolkitUiState>,
    private val onStatus: (String) -> Unit
) {

    // --- METADATA SCANNER ---

    fun scanSingleFile(uri: Uri) {
        toolkitState.update {
            it.copy(
                metadataScanner = it.metadataScanner.copy(
                    selectedUri = uri,
                    selectedCategory = null,
                    isScanning = true,
                    error = null
                )
            )
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                MetadataEngine.scanUri(application, uri)
            }
            result.fold(
                onSuccess = { scan ->
                    toolkitState.update {
                        it.copy(
                            metadataScanner = it.metadataScanner.copy(
                                selectedUri = uri,
                                scanResult = scan,
                                selectedCategory = null,
                                isScanning = false,
                                error = null
                            )
                        )
                    }
                },
                onFailure = { err ->
                    toolkitState.update {
                        it.copy(
                            metadataScanner = it.metadataScanner.copy(
                                isScanning = false,
                                error = err.localizedMessage ?: "Unable to scan file metadata."
                            )
                        )
                    }
                }
            )
        }
    }

    fun selectCategoryFilter(category: MetadataCategory?) {
        toolkitState.update {
            it.copy(metadataScanner = it.metadataScanner.copy(selectedCategory = category))
        }
    }

    fun sendScannedToScraper() {
        val scanner = toolkitState.value.metadataScanner
        val uri = scanner.selectedUri ?: return
        val scan = scanner.scanResult ?: return
        toolkitState.update {
            it.copy(
                activeSubTab = ToolkitSubTab.METADATA_SCRAPE,
                metadataScraper = it.metadataScraper.copy(
                    selectedScrubUri = uri,
                    selectedScrubScan = scan,
                    lastScrubResult = null,
                    scrubStatus = "Loaded '${scan.fileName}' into Metadata Scrubber.",
                    scrubError = null
                )
            )
        }
    }

    fun sendScannedToFileEncrypt() {
        val scanner = toolkitState.value.metadataScanner
        val uri = scanner.selectedUri ?: return
        val name = scanner.scanResult?.fileName ?: FileCryptoEngine.resolveDisplayName(application, uri)
        toolkitState.update {
            it.copy(
                activeSubTab = ToolkitSubTab.FILES,
                fileCrypto = it.fileCrypto.copy(
                    selectedSourceUri = uri,
                    selectedSourceName = name,
                    isEncryptingMode = true,
                    scrubMetadataBeforeEncrypt = true,
                    resultMessage = null,
                    error = null
                )
            )
        }
        onStatus("Loaded '$name' into File Crypto with auto-scrub enabled.")
    }

    fun clearScanner() {
        toolkitState.update {
            it.copy(metadataScanner = MetadataScannerUiState())
        }
    }

    // --- METADATA SCRAPER: SINGLE-FILE LOSSLESS SCRUBBER ---

    fun selectFileForScrubbing(uri: Uri) {
        toolkitState.update {
            it.copy(
                metadataScraper = it.metadataScraper.copy(
                    selectedScrubUri = uri,
                    selectedScrubScan = null,
                    lastScrubResult = null,
                    isScrubbing = true,
                    scrubStatus = null,
                    scrubError = null
                )
            )
        }
        scope.launch {
            val scanRes = withContext(Dispatchers.IO) {
                MetadataEngine.scanUri(application, uri)
            }
            scanRes.fold(
                onSuccess = { scan ->
                    toolkitState.update {
                        it.copy(
                            metadataScraper = it.metadataScraper.copy(
                                selectedScrubUri = uri,
                                selectedScrubScan = scan,
                                isScrubbing = false,
                                scrubStatus = "Ready to strip ${scan.entries.size} tag(s) from '${scan.fileName}'.",
                                scrubError = null
                            )
                        )
                    }
                },
                onFailure = { err ->
                    toolkitState.update {
                        it.copy(
                            metadataScraper = it.metadataScraper.copy(
                                isScrubbing = false,
                                scrubError = err.localizedMessage ?: "Failed to read file for scrubbing."
                            )
                        )
                    }
                }
            )
        }
    }

    fun scrubSelectedFileToUri(destUri: Uri) {
        val srcUri = toolkitState.value.metadataScraper.selectedScrubUri ?: return
        toolkitState.update {
            it.copy(metadataScraper = it.metadataScraper.copy(isScrubbing = true, scrubError = null, scrubStatus = null))
        }
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val scrub = MetadataEngine.scrubUri(application, srcUri).getOrThrow()
                    try {
                        application.contentResolver.openOutputStream(destUri)?.use { out ->
                            out.write(scrub.cleanBytes)
                            out.flush()
                        } ?: error("Unable to open destination file for clean output.")
                        scrub.copy(cleanBytes = ByteArray(0))
                    } finally {
                        SecureMemory.zeroize(scrub.cleanBytes)
                    }
                }
            }
            res.fold(
                onSuccess = { summary ->
                    toolkitState.update {
                        it.copy(
                            metadataScraper = it.metadataScraper.copy(
                                lastScrubResult = summary,
                                isScrubbing = false,
                                scrubStatus = "Saved '${summary.cleanFileName}' (${summary.removedCount} tag(s) stripped).",
                                scrubError = null
                            )
                        )
                    }
                    onStatus("Clean file saved (${summary.removedCount} tags removed).")
                },
                onFailure = { err ->
                    toolkitState.update {
                        it.copy(
                            metadataScraper = it.metadataScraper.copy(
                                isScrubbing = false,
                                scrubError = err.localizedMessage ?: "Metadata scrubbing failed."
                            )
                        )
                    }
                }
            )
        }
    }

    fun scrubSelectedFileToMountedStorage(location: StorageLocationEntity) {
        val scraper = toolkitState.value.metadataScraper
        val scan = scraper.selectedScrubScan ?: return
        val cleanName = MetadataEngine.buildCleanFileName(scan.fileName, scan.fileFormat, scan.mimeType)
        scope.launch {
            val created = withContext(Dispatchers.IO) {
                SafStorageManager.createFileInTree(
                    context = application,
                    treeUriString = location.treeUri,
                    mimeType = scan.mimeType,
                    fileName = cleanName
                )
            }
            created.onSuccess { destUri ->
                scrubSelectedFileToUri(destUri)
            }.onFailure { err ->
                toolkitState.update {
                    it.copy(
                        metadataScraper = it.metadataScraper.copy(
                            scrubError = err.localizedMessage ?: "Cannot write to ${location.label}."
                        )
                    )
                }
            }
        }
    }

    // --- METADATA SCRAPER: BATCH HARVEST & REPORT EXPORT ---

    fun scrapeBatchFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        toolkitState.update {
            it.copy(metadataScraper = it.metadataScraper.copy(isScrapingBatch = true, batchError = null))
        }
        scope.launch {
            val (items, failedCount, firstError) = withContext(Dispatchers.IO) {
                val ok = mutableListOf<BatchMetadataItem>()
                var failures = 0
                var firstErrMsg: String? = null
                uris.take(40).forEach { uri ->
                    val res = MetadataEngine.scanUri(application, uri)
                    res.onSuccess { scan ->
                        ok.add(BatchMetadataItem(uri = uri, result = scan))
                    }.onFailure { err ->
                        failures++
                        if (firstErrMsg == null) {
                            firstErrMsg = err.localizedMessage ?: "Unreadable or unsupported file"
                        }
                    }
                }
                Triple(ok.toList(), failures, firstErrMsg)
            }
            if (items.isEmpty()) {
                toolkitState.update {
                    it.copy(
                        metadataScraper = it.metadataScraper.copy(
                            isScrapingBatch = false,
                            batchError = firstError ?: "Could not inspect any of the selected files."
                        )
                    )
                }
                return@launch
            }
            val fmt = toolkitState.value.metadataScraper.reportFormat
            val report = formatReport(items.map { it.result }, fmt)
            val skipNotice = if (failedCount > 0) "$failedCount file(s) could not be read ($firstError)." else null
            toolkitState.update {
                it.copy(
                    metadataScraper = it.metadataScraper.copy(
                        batchItems = items,
                        isScrapingBatch = false,
                        generatedReport = report,
                        batchError = skipNotice
                    )
                )
            }
            val totalTags = items.sumOf { it.result.entries.size }
            onStatus("Scraped $totalTags metadata tag(s) across ${items.size} file(s).")
        }
    }

    fun scrapeMountedFolder(location: StorageLocationEntity) {
        toolkitState.update {
            it.copy(metadataScraper = it.metadataScraper.copy(isScrapingBatch = true, batchError = null))
        }
        scope.launch {
            val listed = withContext(Dispatchers.IO) {
                SafStorageManager.listInspectableFiles(application, location.treeUri)
            }
            listed.fold(
                onSuccess = { files ->
                    if (files.isEmpty()) {
                        toolkitState.update {
                            it.copy(
                                metadataScraper = it.metadataScraper.copy(
                                    isScrapingBatch = false,
                                    batchError = "No inspectable photos, PDFs, or Office files found in ${location.label}."
                                )
                            )
                        }
                    } else {
                        scrapeBatchFiles(files.map { it.uri })
                    }
                },
                onFailure = { err ->
                    toolkitState.update {
                        it.copy(
                            metadataScraper = it.metadataScraper.copy(
                                isScrapingBatch = false,
                                batchError = err.localizedMessage ?: "Unable to read ${location.label}."
                            )
                        )
                    }
                }
            )
        }
    }

    fun setReportFormat(format: ReportExportFormat) {
        val current = toolkitState.value.metadataScraper
        val report = if (current.batchItems.isEmpty()) "" else formatReport(current.batchItems.map { it.result }, format)
        toolkitState.update {
            it.copy(metadataScraper = it.metadataScraper.copy(reportFormat = format, generatedReport = report))
        }
    }

    fun saveReportToUri(destUri: Uri) {
        val report = toolkitState.value.metadataScraper.generatedReport
        if (report.isBlank()) return
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    application.contentResolver.openOutputStream(destUri)?.use { out ->
                        out.write(report.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Unable to open destination for metadata report.")
                }
            }
            res.onSuccess {
                onStatus("Metadata scraper report exported.")
            }.onFailure { err ->
                toolkitState.update {
                    it.copy(metadataScraper = it.metadataScraper.copy(batchError = err.localizedMessage))
                }
            }
        }
    }

    fun clearScraper() {
        toolkitState.update {
            it.copy(metadataScraper = MetadataScraperUiState())
        }
    }

    private fun formatReport(results: List<com.example.crypto.MetadataScanResult>, format: ReportExportFormat): String =
        when (format) {
            ReportExportFormat.JSON -> MetadataEngine.exportScanReportJson(results)
            ReportExportFormat.TEXT -> MetadataEngine.exportScanReportText(results)
        }
}
