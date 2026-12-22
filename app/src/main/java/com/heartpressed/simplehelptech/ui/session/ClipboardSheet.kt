package com.heartpressed.simplehelptech.ui.session

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.heartpressed.simplehelptech.ui.theme.ClipboardSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipboardSheet(
    remoteText: String,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit,
    onSendAndPaste: (String) -> Unit,
    onFetch: () -> Unit,
) {
    val context = LocalContext.current
    val local = remember {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ClipboardSurface,
        contentColor = Color.White,
        scrimColor = Color(0xCC000000),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(ClipboardSurface)
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text("Clipboard", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text("Local Android clipboard", color = Color(0xFFB8C0D4), fontSize = 13.sp)
            Text(
                local.ifBlank { "(empty)" },
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1C2330), RoundedCornerShape(12.dp))
                    .padding(12.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text("Remote clipboard", color = Color(0xFFB8C0D4), fontSize = 13.sp)
            Text(
                remoteText.ifBlank { "(fetch to preview)" },
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1C2330), RoundedCornerShape(12.dp))
                    .padding(12.dp),
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onSend(local) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3D7BFF), contentColor = Color.White),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Send")
                }
                Button(
                    onClick = { onSendAndPaste(local) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7A4DFF), contentColor = Color.White),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Send & Paste")
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onFetch, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Download, contentDescription = null, tint = Color.White)
                Spacer(Modifier.size(6.dp))
                Text("Fetch", color = Color.White)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
