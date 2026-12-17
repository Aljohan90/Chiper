package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StorageLocationEntity
import com.example.security.SecuritySettings
import com.example.ui.AdvancedToolkitDelegate
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate950

@Composable
fun Ed25519SignerSection(
    delegate: AdvancedToolkitDelegate,
    storageLocations: List<StorageLocationEntity>,
    onCopySecret: (String, String) -> Unit
) {
    val context = LocalContext.current
    val state by delegate.ed25519State.collectAsStateWithLifecycle()

    val pickSignFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) delegate.selectSignTargetUri(uri)
    }
    val pickVerifyFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) delegate.selectVerifyTargetUri(uri)
    }
    val pickManifestFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) delegate.loadManifestFromUri(uri)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Sign & Create Manifest
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ED25519 DIGITAL SIGNER & CHAIN OF CUSTODY", style = MaterialTheme.typography.labelSmall, color = Emerald400)
                Text(
                    "Generates cryptographic SHA-256 + SHA-512 checksums sealed with an Ed25519 detached signature (.cvsig) to prove document authenticity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = delegate::generateEd25519Identity,
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ed25519_keygen_button")
                ) {
                    Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.identity == null) "Generate Ed25519 Signing Key" else "Rotate Ed25519 Key", fontWeight = FontWeight.Bold)
                }

                state.identity?.let { id ->
                    Surface(shape = RoundedCornerShape(10.dp), color = Slate950, border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.4f))) {
                        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Signing FP: ${id.fingerprint}", fontFamily = JetBrainsMono, fontSize = 11.sp, color = Cyan400, fontWeight = FontWeight.Bold)
                                Text(id.publicKeyArmored.lines().getOrNull(1)?.take(32) ?: "", fontFamily = JetBrainsMono, fontSize = 10.sp, color = Slate400)
                            }
                            IconButton(onClick = { onCopySecret(id.publicKeyArmored, "Ed25519 Public Key copied") }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy Ed25519 public key", tint = Emerald400)
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { pickSignFile.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ed25519_pick_sign_file")
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(state.signFileName ?: "Select File to Sign")
                }

                OutlinedTextField(
                    value = state.signNote,
                    onValueChange = delegate::setSignNote,
                    label = { Text("Chain-of-Custody Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = delegate::signSelectedFile,
                    enabled = state.signFileUri != null && !state.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ed25519_sign_button")
                ) {
                    Text("Sign File & Build .cvsig Manifest", fontWeight = FontWeight.Bold)
                }

                state.lastManifest?.let { m ->
                    Surface(shape = RoundedCornerShape(10.dp), color = Slate950, border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.5f))) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("SIGNED MANIFEST (${m.fileName})", style = MaterialTheme.typography.labelSmall, color = Emerald400, fontWeight = FontWeight.Bold)
                            Text("SHA-256: ${m.sha256Hex.take(28)}...", fontFamily = JetBrainsMono, fontSize = 10.sp, color = Slate200)
                            Text("Timestamp: ${m.signedAtUtc}", fontFamily = JetBrainsMono, fontSize = 10.sp, color = Slate400)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onCopySecret(m.manifestJson, ".cvsig Manifest copied") },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            putExtra(Intent.EXTRA_TEXT, m.manifestJson)
                                            type = "application/json"
                                        }
                                        context.startActivity(Intent.createChooser(send, "Share .cvsig Custody Manifest"))
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share")
                                }
                            }
                            if (storageLocations.isNotEmpty()) {
                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    storageLocations.forEach { loc ->
                                        OutlinedButton(
                                            onClick = { delegate.saveManifestToMountedStorage(loc, m) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(loc.label)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Verify File Against Manifest
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("VERIFY CUSTODY MANIFEST", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { pickVerifyFile.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ed25519_pick_verify_file")
                    ) {
                        Text(state.verifyFileName ?: "Pick Target File", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { pickManifestFile.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ed25519_pick_manifest_file")
                    ) {
                        Text("Import .cvsig", maxLines = 1)
                    }
                }

                OutlinedTextField(
                    value = state.verifyManifestInput,
                    onValueChange = delegate::setVerifyManifestInput,
                    label = { Text("Paste .cvsig JSON Manifest") },
                    modifier = Modifier.fillMaxWidth().height(110.dp)
                )

                Button(
                    onClick = delegate::verifyFileSignature,
                    enabled = state.verifyFileUri != null && state.verifyManifestInput.isNotBlank() && !state.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ed25519_verify_button")
                ) {
                    Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Verify Integrity & Signature", fontWeight = FontWeight.Bold)
                }

                state.verificationReport?.let { rep ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Slate950,
                        border = BorderStroke(1.dp, if (rep.isValid) Emerald400 else Rose500)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (rep.isValid) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (rep.isValid) Emerald400 else Rose500
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    rep.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (rep.isValid) Emerald400 else Rose500,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text("Signer: ${rep.signerFingerprint} • Signed: ${rep.signedAtUtc}", fontFamily = JetBrainsMono, fontSize = 10.sp, color = Slate200)
                        }
                    }
                }
                state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Rose500) }
            }
        }
    }
}

@Composable
fun P2pTransferSection(
    delegate: AdvancedToolkitDelegate,
    onCopySecret: (String, String) -> Unit,
    onLoadIntoDecrypt: (String) -> Unit
) {
    val state by delegate.p2pState.collectAsStateWithLifecycle()

    val nearbyPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        delegate.startP2pListeningAndScan()
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("OFFLINE P2P TRANSFER (WI-FI DIRECT / LAN)", style = MaterialTheme.typography.labelSmall, color = Cyan400)
            Text(
                "Exchanges encrypted payloads directly between nearby devices over local Wi-Fi/Hotspot or Wi-Fi Direct using ephemeral X25519 key agreement.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = state.deviceAlias,
                onValueChange = { delegate.updateP2pFields(alias = it) },
                label = { Text("This Device Alias") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
                        } else {
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                        nearbyPermLauncher.launch(perms)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                    modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("p2p_listen_scan_button")
                ) {
                    Icon(Icons.Default.WifiTethering, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Listen & Scan", fontWeight = FontWeight.Bold)
                }
                if (state.listeningPort != null) {
                    OutlinedButton(
                        onClick = delegate::stopP2p,
                        modifier = Modifier.weight(0.8f).heightIn(min = 48.dp)
                    ) {
                        Text("Stop", color = Rose500)
                    }
                }
            }

            Surface(shape = RoundedCornerShape(10.dp), color = Slate950, border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.35f))) {
                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = state.listeningPort?.let { "Encrypted Port Open: $it" } ?: "Listener inactive",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = if (state.listeningPort != null) Emerald400 else Slate400,
                        fontWeight = FontWeight.Bold
                    )
                    Text(state.statusLine, style = MaterialTheme.typography.bodySmall, color = Slate200, fontSize = 11.sp)
                }
            }

            if (state.peers.isNotEmpty()) {
                Text("Discovered Nearby Nodes (tap to target)", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                state.peers.forEach { peer ->
                    OutlinedButton(
                        onClick = { delegate.selectP2pPeer(peer) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("${peer.name} • ${peer.transport} ${peer.host ?: ""}", maxLines = 1)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.targetHost,
                    onValueChange = { delegate.updateP2pFields(host = it) },
                    label = { Text("Peer IP") },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f)
                )
                OutlinedTextField(
                    value = state.targetPort,
                    onValueChange = { delegate.updateP2pFields(port = it) },
                    label = { Text("Port") },
                    singleLine = true,
                    modifier = Modifier.weight(0.7f)
                )
            }

            OutlinedTextField(
                value = state.packetLabel,
                onValueChange = { delegate.updateP2pFields(label = it) },
                label = { Text("Packet Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = state.packetPayload,
                onValueChange = { delegate.updateP2pFields(payload = it) },
                label = { Text("Encrypted Payload, Public Key, or Secret Text") },
                modifier = Modifier.fillMaxWidth().height(100.dp)
            )

            Button(
                onClick = delegate::sendP2pPacket,
                enabled = !state.isSending && state.targetHost.isNotBlank() && state.packetPayload.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("p2p_send_button")
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (state.isSending) "Handshaking X25519..." else "Send Encrypted Packet", fontWeight = FontWeight.Bold)
            }

            if (state.receivedPackets.isNotEmpty()) {
                Text("Received P2P Packets (${state.receivedPackets.size})", style = MaterialTheme.typography.labelSmall, color = Emerald400)
                state.receivedPackets.forEach { pkt ->
                    Surface(shape = RoundedCornerShape(10.dp), color = Slate950, border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.4f))) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${pkt.label} (from ${pkt.senderPeer})", style = MaterialTheme.typography.labelMedium, color = Emerald400, fontWeight = FontWeight.Bold)
                            Text(pkt.payload, fontFamily = JetBrainsMono, fontSize = 11.sp, color = Slate50, maxLines = 4)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onCopySecret(pkt.payload, "P2P payload copied") },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { Text("Copy") }
                                Button(
                                    onClick = { onLoadIntoDecrypt(pkt.payload) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { Text("Open in Decrypt") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BreachAndBenchmarkSection(
    delegate: AdvancedToolkitDelegate,
    securitySettings: SecuritySettings
) {
    val breachResult by delegate.breachResult.collectAsStateWithLifecycle()
    val benchmarkReport by delegate.benchmarkReport.collectAsStateWithLifecycle()
    val isBenchmarking by delegate.isBenchmarking.collectAsStateWithLifecycle()
    var probeInput by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Offline Breach Bloom-Filter Checker
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("OFFLINE BREACH PASSWORD BLOOM FILTER", style = MaterialTheme.typography.labelSmall, color = Amber400)
                Text(
                    "Tests passphrases completely offline against a local 32 KiB SHA-256 Bloom filter containing 10,300+ common leaked passwords, keyboard walks, and PIN patterns.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = probeInput,
                    onValueChange = {
                        probeInput = it
                        delegate.checkOfflineBreach(it)
                    },
                    label = { Text("Enter passphrase to check offline...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("offline_breach_probe_input")
                )

                breachResult?.let { res ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Slate950,
                        border = BorderStroke(1.dp, if (res.isCompromised) Rose500 else Emerald400)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (res.isCompromised) Icons.Default.Warning else Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = if (res.isCompromised) Rose500 else Emerald400,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    res.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (res.isCompromised) Rose500 else Emerald400,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            res.reasons.forEach { reason ->
                                Text("• $reason", fontSize = 11.sp, color = Slate200)
                            }
                            Text(
                                "Bloom Filter Status: ${if (res.bloomLoaded) "Active (Offline ROM)" else "Dictionary fallback"}",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = Slate400
                            )
                        }
                    }
                }
            }
        }

        // Adaptive Argon2id Calibration Benchmark
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ADAPTIVE ARGON2ID DEVICE CALIBRATION", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                Text(
                    "Benchmarks 32 MiB to 96 MiB Argon2id derivation directly on your phone's CPU/RAM and applies the strongest cost tier within 0.5–1.0s.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(shape = RoundedCornerShape(10.dp), color = Slate950, border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.35f))) {
                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Active Profile: ${securitySettings.argon2ProfileName}", style = MaterialTheme.typography.labelMedium, color = Emerald400, fontWeight = FontWeight.Bold)
                        Text(
                            "Memory: ${securitySettings.argon2MemoryKb / 1024} MiB • Iterations: ${securitySettings.argon2Iterations} • Lanes: ${securitySettings.argon2Parallelism}",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = Slate200
                        )
                    }
                }

                Button(
                    onClick = delegate::runArgon2Calibration,
                    enabled = !isBenchmarking,
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("run_argon2_benchmark_button")
                ) {
                    if (isBenchmarking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Benchmarking CPU/RAM...")
                    } else {
                        Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Benchmark & Calibrate Argon2id", fontWeight = FontWeight.Bold)
                    }
                }

                benchmarkReport?.let { rep ->
                    Surface(shape = RoundedCornerShape(12.dp), color = Slate950, border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.45f))) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(rep.deviceSummary, style = MaterialTheme.typography.labelMedium, color = Emerald400, fontWeight = FontWeight.Bold)
                            rep.results.forEach { row ->
                                Text(
                                    text = "${if (row.isRecommended) "★ " else "  "}${row.profile.name}: ${row.durationMs} ms",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = if (row.isRecommended) Cyan400 else Slate400
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
