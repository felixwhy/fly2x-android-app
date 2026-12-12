package com.fly2x.metrics.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fly2x.metrics.ui.components.GlassCard

enum class WorkoutKind { SQUATS, PUSH_UPS }

@Composable
fun WorkoutScreen(
    squats: String,
    pushUps: String,
    onCountChange: (WorkoutKind, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = "锻炼记录",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "手动计数，随所选日期一起同步到服务器",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            ExerciseCounterCard(
                title = "深蹲",
                hint = "徒手深蹲次数",
                input = squats,
                onInputChange = { onCountChange(WorkoutKind.SQUATS, it) },
            )
        }

        item {
            ExerciseCounterCard(
                title = "俯卧撑",
                hint = "标准俯卧撑次数",
                input = pushUps,
                onInputChange = { onCountChange(WorkoutKind.PUSH_UPS, it) },
            )
        }

        item {
            GlassCard {
                Text(
                    text = "合计",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${(squats.toIntOrNull() ?: 0) + (pushUps.toIntOrNull() ?: 0)} 次",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun ExerciseCounterCard(
    title: String,
    hint: String,
    input: String,
    onInputChange: (String) -> Unit,
) {
    val current = input.toIntOrNull() ?: 0

    fun adjust(delta: Int) {
        onInputChange((current + delta).coerceAtLeast(0).toString())
    }

    GlassCard {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { next ->
                if (next.isEmpty() || next.all { it.isDigit() }) onInputChange(next)
            },
            label = { Text("次数") },
            placeholder = { Text("0") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            listOf(-1, 1, 5).forEach { delta ->
                OutlinedButton(
                    onClick = { adjust(delta) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(if (delta > 0) "+$delta" else "$delta")
                }
            }
        }
    }
}
