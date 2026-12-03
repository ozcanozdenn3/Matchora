package com.matchora.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp

@Composable
internal expect fun rememberNativeGalleryPicker(onPhoto: (ImageBitmap) -> Unit, onError: (String) -> Unit): () -> Unit

@Composable
internal expect fun rememberNativeCameraPicker(onPhoto: (ImageBitmap) -> Unit, onError: (String) -> Unit): () -> Unit

/** Shared entry point for passport, chat, verification and memories. */
@Composable
fun rememberGalleryPhotoPicker(onPhotoPicked: (ImageBitmap) -> Unit): () -> Unit {
    var choose by remember { mutableStateOf(false) }
    var pendingSource by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var errorFromCamera by remember { mutableStateOf(false) }
    val gallery = rememberNativeGalleryPicker(onPhotoPicked) { error = it; errorFromCamera = false }
    val camera = rememberNativeCameraPicker(onPhotoPicked) { error = it; errorFromCamera = true }
    LaunchedEffect(choose, pendingSource) {
        val source = pendingSource
        if (!choose && source != null) {
            // Reset only after launching: clearing the key first cancels this effect before the picker opens.
            kotlinx.coroutines.delay(90)
            if (source == "camera") camera() else gallery()
            pendingSource = null
        }
    }
    if (choose) AlertDialog(
        onDismissRequest = { choose = false },
        title = { Text("Fotoğraf ekle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Paylaşmak veya doğrulamak istediğin görselin kaynağını seç.", style = MaterialTheme.typography.bodySmall)
                MPremiumMenuRow(
                    text = "Galeriden fotoğraf seç",
                    subtitle = "Albümünden mevcut bir görsel yükle",
                    icon = Icons.Rounded.PhotoLibrary,
                    onClick = { choose = false; pendingSource = "gallery" }
                )
                MPremiumMenuRow(
                    text = "Kamerayla fotoğraf çek",
                    subtitle = "Anlık fotoğraf çek ve kullan",
                    icon = Icons.Rounded.PhotoCamera,
                    onClick = { choose = false; pendingSource = "camera" }
                )
            }
        },
        confirmButton = { TextButton(onClick = { choose = false }) { Text("Vazgeç") } }
    )
    error?.let { message ->
        val normalizedMessage = message.lowercase().replace("\u0307", "").replace('ı', 'i')
        val permissionIssue = "izin" in normalizedMessage || "ayarlar" in normalizedMessage
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text(if (errorFromCamera) "Kamera erişimi" else "Fotoğraf erişimi") },
            text = { Text(message) },
            confirmButton = {
                if (permissionIssue) {
                    TextButton(onClick = { error = null; openApplicationSettings() }) { Text("Ayarları aç") }
                } else {
                    TextButton(onClick = { error = null }) { Text("Tamam") }
                }
            },
            dismissButton = if (permissionIssue) {
                { TextButton(onClick = { error = null }) { Text("Kapat") } }
            } else null
        )
    }
    return { choose = true }
}
