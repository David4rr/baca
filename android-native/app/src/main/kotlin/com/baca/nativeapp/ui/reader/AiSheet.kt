package com.baca.nativeapp.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.theme.BacaPalette
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AiExplanationSheet(
    chapterTitle: String,
    excerpt: String,
    palette: BacaPalette,
    onAskAi: suspend (String) -> Result<String>,
    onDismiss: () -> Unit,
) {
    var question by remember { mutableStateOf("Ringkas dan jelaskan makna bagian ini: $chapterTitle") }
    var answer by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = palette.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Gemini AI Assistant", fontFamily = FontFamily.Serif, fontSize = 20.sp, color = palette.textPrimary)
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                label = { Text("Pertanyaan / Topik") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                enabled = !loading && question.isNotBlank(),
                onClick = {
                    loading = true
                    answer = null
                    val prompt = "${question.trim()}\n\nKonteks ($chapterTitle):\n${excerpt.take(1600)}"
                    scope.launch {
                        onAskAi(prompt)
                            .onSuccess { answer = it }
                            .onFailure { answer = "Error: ${it.message}" }
                        loading = false
                    }
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = palette.textPrimary, contentColor = palette.bg),
            ) {
                if (loading) LoadingIndicator(color = palette.bg, modifier = Modifier.size(18.dp)) else Text("Tanya Gemini")
            }
            answer?.let {
                Text(it, fontSize = 14.sp, lineHeight = 22.sp, color = palette.textPrimary)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
