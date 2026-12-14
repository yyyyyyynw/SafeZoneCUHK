package com.example.safezonecuhk.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.safezonecuhk.api.FcmMessageManager
import com.example.safezonecuhk.api.RetrofitClient
import com.example.safezonecuhk.model.ChatMessage
import com.example.safezonecuhk.model.ChatMessageCreate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CHAT_HISTORY_LIMIT = 200

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    navController: NavController,
    eventId: String,
    eventTitle: String,
    userName: String,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var inputText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var isSending by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }

    // 初始化：獲取歷史記錄
    LaunchedEffect(eventId) {
        try {
            messages = RetrofitClient.instance
                .getChats(eventId, CHAT_HISTORY_LIMIT)
                .distinctBy { it.dedupKey() }
            loadError = null
        } catch (e: Exception) {
            loadError = e.message ?: "Failed to load history"
            Toast.makeText(context, "Failed to load history", Toast.LENGTH_SHORT).show()
        } finally {
            isLoading = false
        }
    }

    // 監聽 FCM 實時消息
    LaunchedEffect(eventId) {
        FcmMessageManager.chatFlow.collect { newMessage ->
            if (newMessage.event_id == eventId &&
                messages.none { it.dedupKey() == newMessage.dedupKey() }
            ) {
                messages = messages + newMessage
            }
        }
    }

    // 保底更新：FCM 憑證未設定或推送延遲時，仍能每 8 秒看到新訊息
    LaunchedEffect(eventId) {
        while (true) {
            delay(8_000)
            try {
                val latest = RetrofitClient.instance.getChats(eventId, CHAT_HISTORY_LIMIT)
                val known = messages.mapTo(mutableSetOf()) { it.dedupKey() }
                val additions = latest.filterNot { it.dedupKey() in known }
                if (additions.isNotEmpty()) {
                    messages = messages + additions
                }
            } catch (e: Exception) {
                // 背景更新失敗不用打擾使用者，下一輪會再試
            }
        }
    }

    // 有新訊息時捲到底部
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "Chat Room", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = eventTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Exit Chat"
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    isLoading -> CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center)
                    )

                    messages.isEmpty() -> Text(
                        text = loadError ?: "No messages yet. Say hello!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center)
                    )

                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messages, key = { it.dedupKey() }) { message ->
                            ChatBubble(
                                message = message,
                                isMe = message.sender_email == userEmail
                            )
                        }
                    }
                }
            }

            // 輸入框區域
            Surface(
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("Type a message...") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        maxLines = 3,
                        enabled = !isSending
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            val text = inputText.trim()
                            if (text.isEmpty() || isSending) {
                                return@IconButton
                            }

                            isSending = true
                            scope.launch {
                                try {
                                    val sent = RetrofitClient.instance.sendMessage(
                                        ChatMessageCreate(event_id = eventId, content = text)
                                    )
                                    if (messages.none { it.dedupKey() == sent.dedupKey() }) {
                                        messages = messages + sent
                                    }
                                    inputText = ""
                                } catch (e: Exception) {
                                    Toast.makeText(
                                        context,
                                        "Failed to send: ${e.message}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } finally {
                                    isSending = false
                                }
                            }
                        },
                        enabled = !isSending && inputText.isNotBlank(),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        )
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.width(20.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatBubble(message: ChatMessage, isMe: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        if (!isMe) {
            Text(
                text = message.sender_name.ifBlank { "Anonymous" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
            )
        }

        Surface(
            color = if (isMe) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            shape = if (isMe) {
                RoundedCornerShape(16.dp, 16.dp, 2.dp, 16.dp)
            } else {
                RoundedCornerShape(16.dp, 16.dp, 16.dp, 2.dp)
            },
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isMe) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

/** 用來去重：同一則訊息可能同時從歷史記錄與 FCM 送達。 */
private fun ChatMessage.dedupKey(): String =
    "$sender_email|${timestamp.orEmpty()}|$content"
