package com.example.ui.daily

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalInstrumentColors

@Composable
fun PrivacyCryptoSection(
    state: DailyFieldUiState,
    viewModel: DailyFieldViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val instrument = LocalInstrumentColors.current
    val copiedMsg = stringResource(R.string.privacy_copied)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onPhotoPicked(uri)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Media EXIF Scrubber
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.privacy_scrubber_title), style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = stringResource(R.string.privacy_scrubber_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("pick_photo_exif_button")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.privacy_pick_photo))
                        }
                        Button(
                            onClick = viewModel::scrubSelectedPhoto,
                            enabled = state.pickedImageUri != null && !state.scrubbingInProgress,
                            modifier = Modifier.weight(1f).testTag("scrub_save_button")
                        ) {
                            if (state.scrubbingInProgress) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text(stringResource(R.string.privacy_save_clean))
                            }
                        }
                    }

                    val inspection = state.exifInspection
                    if (inspection != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (inspection.hasGps) {
                                        stringResource(R.string.privacy_exif_gps_warn, inspection.tags.size)
                                    } else {
                                        stringResource(R.string.privacy_exif_count, inspection.tags.size)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (inspection.hasGps) instrument.photonAmber else MaterialTheme.colorScheme.primary
                                )
                                inspection.tags.take(6).forEach { (k, v) ->
                                    Text(
                                        text = "$k: $v",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (state.scrubbedResult != null) {
                        Text(
                            text = stringResource(R.string.privacy_scrubbed_saved, state.scrubbedResult.removedTagCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = instrument.emeraldLock
                        )
                    }
                }
            }

            // 2. CleanLink & Offline QR Generator
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Link, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text(stringResource(R.string.privacy_cleanlink_title), style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedTextField(
                        value = state.urlInput,
                        onValueChange = viewModel::updateUrlInput,
                        modifier = Modifier.fillMaxWidth().testTag("cleanlink_input"),
                        label = { Text(stringResource(R.string.privacy_cleanlink_hint)) },
                        singleLine = true
                    )
                    if (state.cleanedUrl.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.cleanedUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = instrument.emeraldLock,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Clean URL", state.cleanedUrl))
                                onShowMessage(copiedMsg)
                            }) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.privacy_copy))
                            }
                        }
                    }
                    state.qrBitmap?.let { bmp ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = stringResource(R.string.privacy_qr_cd),
                                modifier = Modifier.size(180.dp).padding(10.dp)
                            )
                        }
                    }
                }
            }

            // 3. Offline TOTP 2FA Generator
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.privacy_totp_title), style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedTextField(
                        value = state.totpInput,
                        onValueChange = viewModel::updateTotpInput,
                        modifier = Modifier.fillMaxWidth().testTag("totp_secret_input"),
                        label = { Text(stringResource(R.string.privacy_totp_hint)) },
                        singleLine = true
                    )
                    state.totpResult?.let { totp ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(totp.label, style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = totp.code,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = instrument.emeraldLock
                                )
                            }
                            Text(
                                text = "${totp.remainingSeconds}s",
                                style = MaterialTheme.typography.titleMedium,
                                color = instrument.photonAmber
                            )
                        }
                    }
                }
            }

            // 4. Local AES-256-GCM Text Encryptor
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text(stringResource(R.string.privacy_aes_title), style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedTextField(
                        value = state.cryptoInput,
                        onValueChange = viewModel::updateCryptoInput,
                        modifier = Modifier.fillMaxWidth().testTag("aes_text_input"),
                        label = { Text(stringResource(R.string.privacy_aes_text_hint)) },
                        maxLines = 3
                    )
                    OutlinedTextField(
                        value = state.cryptoPassword,
                        onValueChange = viewModel::updateCryptoPassword,
                        modifier = Modifier.fillMaxWidth().testTag("aes_pass_input"),
                        label = { Text(stringResource(R.string.privacy_aes_pass_hint)) },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = viewModel::encryptCrypto, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.privacy_aes_encrypt))
                        }
                        OutlinedButton(onClick = viewModel::decryptCrypto, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.privacy_aes_decrypt))
                        }
                    }
                    if (state.cryptoError) {
                        Text(
                            text = stringResource(R.string.privacy_aes_error),
                            style = MaterialTheme.typography.bodySmall,
                            color = instrument.crimsonAlert
                        )
                    }
                    if (state.cryptoOutput.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = state.cryptoOutput,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("AES", state.cryptoOutput))
                                    onShowMessage(copiedMsg)
                                }) {
                                    Text(stringResource(R.string.privacy_copy))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
