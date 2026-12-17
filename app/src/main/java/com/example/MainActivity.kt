package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.CipherSubTab
import com.example.ui.VaultTab
import com.example.ui.VaultViewModel
import com.example.ui.components.CipherBottomNav
import com.example.ui.components.CipherNavigationRail
import com.example.ui.components.CipherTopBar
import com.example.ui.components.SecuritySettingsDialog
import com.example.ui.components.StorageBrowserDialog
import com.example.ui.screens.CalculatorCoverScreen
import com.example.ui.screens.DecryptScreen
import com.example.ui.screens.EncryptDecryptUnifiedScreen
import com.example.ui.screens.EncryptScreen
import com.example.ui.screens.NotepadScreen
import com.example.ui.screens.PassphraseScreen
import com.example.ui.screens.StegoScreen
import com.example.ui.screens.ToolkitScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private var incomingIntentState by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incomingIntentState = intent

        setContent {
            MyApplicationTheme {
                val vm: VaultViewModel = viewModel()
                val settings by vm.securitySettings.collectAsStateWithLifecycle()
                val isCalculatorUnlocked by vm.isCalculatorSessionUnlocked.collectAsStateWithLifecycle()

                // Apply or clear FLAG_SECURE dynamically to block screenshots & recents thumbnails
                LaunchedEffect(settings.flagSecureEnabled) {
                    if (settings.flagSecureEnabled) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                LaunchedEffect(incomingIntentState) {
                    val incoming = incomingIntentState
                    if (incoming != null) {
                        vm.handleIncomingIntent(incoming)
                        incomingIntentState = null
                    }
                }

                if (settings.calculatorCoverEnabled && !isCalculatorUnlocked) {
                    CalculatorCoverScreen(
                        secretPin = settings.calculatorSecretPin,
                        onUnlock = vm::unlockCalculatorCover
                    )
                } else {
                    CipherVaultApp(viewModel = vm)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingIntentState = intent
    }
}

@Composable
fun CipherVaultApp(
    viewModel: VaultViewModel = viewModel()
) {
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val cipherSubTab by viewModel.cipherSubTab.collectAsStateWithLifecycle()
    val encryptState by viewModel.encryptState.collectAsStateWithLifecycle()
    val decryptState by viewModel.decryptState.collectAsStateWithLifecycle()
    val keygenState by viewModel.keygenState.collectAsStateWithLifecycle()
    val toolkitState by viewModel.toolkitState.collectAsStateWithLifecycle()
    val savedMessages by viewModel.savedMessages.collectAsStateWithLifecycle()
    val filteredMessages by viewModel.filteredMessages.collectAsStateWithLifecycle()
    val storageLocations by viewModel.storageLocations.collectAsStateWithLifecycle()
    val storageStatuses by viewModel.storageStatuses.collectAsStateWithLifecycle()
    val asymmetricKeys by viewModel.asymmetricKeys.collectAsStateWithLifecycle()
    val storageBrowserState by viewModel.storageBrowserState.collectAsStateWithLifecycle()
    val vaultStatusMessage by viewModel.vaultStatusMessage.collectAsStateWithLifecycle()

    val securitySettings by viewModel.securitySettings.collectAsStateWithLifecycle()
    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val isDecoyMode by viewModel.isDecoyMode.collectAsStateWithLifecycle()
    val vaultLockError by viewModel.vaultLockError.collectAsStateWithLifecycle()
    val clipboardCountdown by viewModel.clipboardCountdown.collectAsStateWithLifecycle()
    val isBenchmarkingArgon2 by viewModel.advancedToolkit.isBenchmarking.collectAsStateWithLifecycle()

    val vaultSearchQuery by viewModel.vaultSearchQuery.collectAsStateWithLifecycle()
    val vaultFilter by viewModel.vaultFilter.collectAsStateWithLifecycle()
    val vaultSelectedMessage by viewModel.vaultSelectedMessage.collectAsStateWithLifecycle()
    val vaultDecryptPlaintext by viewModel.vaultDecryptPlaintext.collectAsStateWithLifecycle()
    val vaultDecryptError by viewModel.vaultDecryptError.collectAsStateWithLifecycle()
    val isVaultDecrypting by viewModel.isVaultDecrypting.collectAsStateWithLifecycle()

    var showSecuritySettings by remember { mutableStateOf(false) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Background auto-lock observer
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.onAppBackgrounded()
            } else if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStorageStatuses()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Inactivity timeout monitor (active only when master lock is enabled & currently unlocked)
    LaunchedEffect(lastInteractionMs, securitySettings.autoLockSeconds, securitySettings.isVaultLockEnabled, isVaultUnlocked) {
        val timeoutSec = securitySettings.autoLockSeconds
        if (securitySettings.isVaultLockEnabled && isVaultUnlocked && timeoutSec > 0) {
            delay(timeoutSec * 1000L)
            viewModel.lockVaultNow(zeroizeActiveFields = false)
        }
    }

    LaunchedEffect(vaultStatusMessage) {
        val msg = vaultStatusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeVaultStatusMessage()
        }
    }

    if (currentTab != VaultTab.ENCRYPT) {
        BackHandler {
            viewModel.switchTab(VaultTab.ENCRYPT)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        lastInteractionMs = System.currentTimeMillis()
                    }
                }
            }
    ) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                CipherNavigationRail(
                    currentTab = currentTab,
                    onTabSelected = {
                        lastInteractionMs = System.currentTimeMillis()
                        viewModel.switchTab(it)
                    }
                )
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                topBar = {
                    CipherTopBar(
                        clipboardCountdown = clipboardCountdown,
                        isVaultLockEnabled = securitySettings.isVaultLockEnabled,
                        isVaultUnlocked = isVaultUnlocked,
                        flagSecureActive = securitySettings.flagSecureEnabled,
                        onOpenSecuritySettings = { showSecuritySettings = true },
                        onLockVaultNow = {
                            viewModel.lockVaultNow()
                            scope.launch { snackbarHostState.showSnackbar("Vault locked.") }
                        },
                        onClearClipboardNow = viewModel::clearClipboardNow,
                        onZeroize = {
                            viewModel.zeroizeAllData()
                            scope.launch { snackbarHostState.showSnackbar("Sensitive memory & clipboard zeroized.") }
                        }
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        CipherBottomNav(
                            currentTab = currentTab,
                            onTabSelected = {
                                lastInteractionMs = System.currentTimeMillis()
                                viewModel.switchTab(it)
                            }
                        )
                    }
                },
                snackbarHost = { SnackbarHost(snackbarHostState) }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "TabContentAnimation"
                    ) { tab ->
                        when (tab) {
                            VaultTab.ENCRYPT -> EncryptDecryptUnifiedScreen(
                                encryptState = encryptState,
                                decryptState = decryptState,
                                onPlaintextChanged = viewModel::onPlaintextChanged,
                                onEncryptPassphraseChanged = viewModel::onEncryptPassphraseChanged,
                                onToggleEncryptPassphraseVisibility = viewModel::toggleEncryptPassphraseVisibility,
                                onCipherModeSelected = viewModel::onCipherModeSelected,
                                onAttachEncryptKeyfile = viewModel::attachEncryptKeyfile,
                                onClearEncryptKeyfile = viewModel::clearEncryptKeyfile,
                                onCopySecret = viewModel::copySecret,
                                onShowStatus = viewModel::showStatus,
                                onPerformEncrypt = viewModel::performEncrypt,
                                onSaveEncryptedToVault = viewModel::saveEncryptedToVault,
                                onPayloadInputChanged = viewModel::onPayloadInputChanged,
                                onDecryptPassphraseChanged = viewModel::onDecryptPassphraseChanged,
                                onToggleDecryptPassphraseVisibility = viewModel::toggleDecryptPassphraseVisibility,
                                onAttachDecryptKeyfile = viewModel::attachDecryptKeyfile,
                                onClearDecryptKeyfile = viewModel::clearDecryptKeyfile,
                                onPerformDecrypt = viewModel::performDecrypt,
                                onClearDecrypt = viewModel::clearDecrypt
                            )

                            VaultTab.VAULT -> VaultScreen(
                                messages = filteredMessages,
                                totalMessageCount = savedMessages.size,
                                storageLocations = storageLocations,
                                storageStatuses = storageStatuses,
                                searchQuery = vaultSearchQuery,
                                selectedFilter = vaultFilter,
                                selectedMessage = vaultSelectedMessage,
                                vaultDecryptPlaintext = vaultDecryptPlaintext,
                                vaultDecryptError = vaultDecryptError,
                                isVaultDecrypting = isVaultDecrypting,
                                securitySettings = securitySettings,
                                isVaultUnlocked = isVaultUnlocked,
                                isDecoyMode = isDecoyMode,
                                vaultLockError = vaultLockError,
                                securityManager = viewModel.securityManager,
                                advancedToolkit = viewModel.advancedToolkit,
                                onUnlockVaultPassphrase = viewModel::verifyVaultUnlock,
                                onBiometricUnlockSuccess = viewModel::onBiometricUnlockSuccess,
                                onNfcUnlockDetected = viewModel::verifyNfcHardwareUnlock,
                                onSearchChanged = viewModel::onVaultSearchChanged,
                                onFilterSelected = viewModel::onVaultFilterSelected,
                                onSelectMessage = viewModel::selectVaultMessage,
                                onDecryptVaultMessage = viewModel::decryptVaultMessage,
                                onDeleteMessage = viewModel::deleteVaultMessage,
                                onClearEntireVault = viewModel::clearEntireVault,
                                onAddStorageLocation = viewModel::addStorageLocation,
                                onReconnectStorageLocation = viewModel::reconnectStorageLocation,
                                onRemoveStorageLocation = viewModel::removeStorageLocation,
                                onExportVaultToLocation = viewModel::exportVaultToLocation,
                                onBrowseStorageLocation = viewModel::openStorageBrowser,
                                onCopySecret = viewModel::copySecret,
                                onShowStatus = viewModel::showStatus
                            )

                            VaultTab.STEGO -> StegoScreen(
                                state = toolkitState.stego,
                                storageLocations = storageLocations,
                                onSelectCarrier = viewModel::selectStegoCarrier,
                                onPayloadChanged = viewModel::onStegoPayloadInputChanged,
                                onPassphraseChanged = viewModel::onStegoPassphraseChanged,
                                onUseLastEncrypted = viewModel::useLastEncryptedInStego,
                                onEncodeStego = viewModel::encodeStegoPreview,
                                onSaveStegoPng = viewModel::saveStegoPngToUri,
                                onSaveToMountedStorage = viewModel::saveStegoPngToMountedStorage,
                                onExtractStego = viewModel::extractStegoFromCarrier,
                                onClear = viewModel::clearStego,
                                onLoadIntoDecrypt = viewModel::loadPayloadIntoDecrypt,
                                onCopySecret = viewModel::copySecret,
                                onShowStatus = viewModel::showStatus
                            )

                            VaultTab.NOTEPAD -> ToolkitScreen(
                                state = toolkitState.copy(activeSubTab = com.example.ui.ToolkitSubTab.NOTEPAD),
                                storageLocations = storageLocations,
                                metadataToolkit = viewModel.metadataToolkit,
                                notepadDelegate = viewModel.notepadDelegate,
                                onSwitchSubTab = viewModel::switchToolkitSubTab,
                                onSetFileCryptoMode = viewModel::setFileCryptoMode,
                                onSelectFileForCrypto = viewModel::selectFileForCrypto,
                                onFileCryptoPassphraseChanged = viewModel::onFileCryptoPassphraseChanged,
                                onFileCryptoKdfChanged = viewModel::onFileCryptoKdfChanged,
                                onToggleFileScrubBeforeEncrypt = viewModel::onToggleFileScrubBeforeEncrypt,
                                onAttachFileCryptoKeyfile = viewModel::attachFileCryptoKeyfile,
                                onClearFileCryptoKeyfile = viewModel::clearFileCryptoKeyfile,
                                onClearFileCrypto = viewModel::clearFileCrypto,
                                onExecuteFileCryptoToUri = viewModel::executeFileCryptoToUri,
                                onEncryptFileToMountedStorage = viewModel::encryptFileToMountedStorage,
                                onAddShredTargets = viewModel::addShredTargets,
                                onRemoveShredTarget = viewModel::removeShredTarget,
                                onClearShredQueue = viewModel::clearShredQueue,
                                onSelectShredStandard = viewModel::setShredStandard,
                                onToggleShredScrambleName = viewModel::setShredScrambleName,
                                onToggleShredVerifyFinalPass = viewModel::setShredVerifyFinalPass,
                                onLoadMountedFilesForShredder = viewModel::loadMountedFilesForShredder,
                                onCloseShredderMountedBrowser = viewModel::closeShredderMountedBrowser,
                                onAddMountedFileToShredder = viewModel::addMountedFileToShredder,
                                onExecuteShred = viewModel::executeShredQueue,
                                onCopySecret = viewModel::copySecret
                            )

                            VaultTab.TOOLKIT -> ToolkitScreen(
                                state = toolkitState,
                                storageLocations = storageLocations,
                                metadataToolkit = viewModel.metadataToolkit,
                                notepadDelegate = viewModel.notepadDelegate,
                                onSwitchSubTab = viewModel::switchToolkitSubTab,
                                onSetFileCryptoMode = viewModel::setFileCryptoMode,
                                onSelectFileForCrypto = viewModel::selectFileForCrypto,
                                onFileCryptoPassphraseChanged = viewModel::onFileCryptoPassphraseChanged,
                                onFileCryptoKdfChanged = viewModel::onFileCryptoKdfChanged,
                                onToggleFileScrubBeforeEncrypt = viewModel::onToggleFileScrubBeforeEncrypt,
                                onAttachFileCryptoKeyfile = viewModel::attachFileCryptoKeyfile,
                                onClearFileCryptoKeyfile = viewModel::clearFileCryptoKeyfile,
                                onClearFileCrypto = viewModel::clearFileCrypto,
                                onExecuteFileCryptoToUri = viewModel::executeFileCryptoToUri,
                                onEncryptFileToMountedStorage = viewModel::encryptFileToMountedStorage,
                                onAddShredTargets = viewModel::addShredTargets,
                                onRemoveShredTarget = viewModel::removeShredTarget,
                                onClearShredQueue = viewModel::clearShredQueue,
                                onSelectShredStandard = viewModel::setShredStandard,
                                onToggleShredScrambleName = viewModel::setShredScrambleName,
                                onToggleShredVerifyFinalPass = viewModel::setShredVerifyFinalPass,
                                onLoadMountedFilesForShredder = viewModel::loadMountedFilesForShredder,
                                onCloseShredderMountedBrowser = viewModel::closeShredderMountedBrowser,
                                onAddMountedFileToShredder = viewModel::addMountedFileToShredder,
                                onExecuteShred = viewModel::executeShredQueue,
                                onCopySecret = viewModel::copySecret
                            )

                            VaultTab.KEYGEN -> PassphraseScreen(
                                state = keygenState,
                                securitySettings = securitySettings,
                                isBenchmarkingArgon2 = isBenchmarkingArgon2,
                                onRunArgon2Benchmark = viewModel.advancedToolkit::runArgon2Calibration,
                                onRegenerateDiceware = viewModel::regenerateDiceware,
                                onDicewareWordsChanged = viewModel::onDicewareWordsChanged,
                                onRegenerateComplexKey = viewModel::regenerateComplexKey,
                                onComplexLengthChanged = viewModel::onComplexLengthChanged,
                                onIncludeSymbolsToggled = viewModel::onIncludeSymbolsToggled,
                                onCopySecret = viewModel::copySecret,
                                onApplyToEncrypt = viewModel::applyPassphraseToEncrypt
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSecuritySettings) {
        val bioAvailable = remember(viewModel.securityManager) { viewModel.securityManager.isBiometricAvailable() }
        SecuritySettingsDialog(
            settings = securitySettings,
            biometricAvailable = bioAvailable,
            securityManager = viewModel.securityManager,
            isBenchmarkingArgon2 = isBenchmarkingArgon2,
            storageLocations = storageLocations,
            onUpdatePrivacy = viewModel::updatePrivacySettings,
            onEnableMasterLock = viewModel::enableMasterLock,
            onDisableMasterLock = viewModel::disableMasterLock,
            onEnableDuressPin = viewModel::enableDuressPin,
            onClearDuressPin = viewModel::clearDuressPin,
            onUpdateCalculatorCover = viewModel::updateCalculatorCoverSettings,
            onEnrollNfcKey = viewModel::enrollNfcHardwareToken,
            onClearNfcKey = viewModel::clearNfcHardwareToken,
            onRunArgon2Benchmark = viewModel.advancedToolkit::runArgon2Calibration,
            onExportApkToMountedStorage = viewModel::exportApkToMountedStorage,
            onCopySecret = viewModel::copySecret,
            onShowStatus = viewModel::showStatus,
            onDismiss = { showSecuritySettings = false }
        )
    }

    if (storageBrowserState.location != null) {
        StorageBrowserDialog(
            state = storageBrowserState,
            onOpenFile = viewModel::openSafFile,
            onDismiss = viewModel::closeStorageBrowser
        )
    }
}
