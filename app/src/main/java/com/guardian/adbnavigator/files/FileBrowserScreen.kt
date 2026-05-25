// ============================================================
// files/FileBrowserScreen.kt (Glassmorphic Explorer UI)
// ============================================================
package com.guardian.adbnavigator.files

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun FileBrowserScreen(vm: FileBrowserViewModel = viewModel()) {
    val state by vm.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .padding(16.dp)
    ) {
        // --- Header / Breadcrumb ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { vm.navigateBack() },
                enabled = state.currentPath != "/"
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                text = "Explorer",
                style = MaterialTheme.typography.headlineMedium,
                color = Color(0xFF00E5FF),
                fontWeight = FontWeight.Bold
            )
        }
        
        Text(
            text = state.currentPath,
            color = Color.Gray,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 12.dp, bottom = 12.dp)
        )

        Spacer(Modifier.height(8.dp))

        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color(0xFF00E5FF))
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1E1E1E))
            ) {
                items(state.files) { file ->
                    FileRow(
                        file = file,
                        onClick = {
                            if (file.isDir) vm.loadPath(file.path)
                        },
                        onDelete = { vm.deleteFile(file) },
                        onDownload = { vm.downloadFile(file) }
                    )
                    HorizontalDivider(color = Color(0xFF2E2E2E), thickness = 0.5.dp)
                }
            }
        }
    }
}

@Composable
private fun FileRow(
    file: AdbFile,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onDownload: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (file.isDir) Color(0xFF00E5FF).copy(alpha = 0.1f) else Color.DarkGray.copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (file.isDir) Icons.Default.Folder else Icons.Default.InsertDriveFile,
                contentDescription = null,
                tint = if (file.isDir) Color(0xFF00E5FF) else Color.LightGray,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "${file.date}  ${file.size}",
                color = Color.Gray,
                fontSize = 11.sp
            )
        }

        if (!file.isDir) {
            IconButton(onClick = onDownload) {
                Icon(Icons.Default.Download, contentDescription = "Download", tint = Color.LightGray, modifier = Modifier.size(18.dp))
            }
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.DarkGray, modifier = Modifier.size(18.dp))
        }
    }
}
