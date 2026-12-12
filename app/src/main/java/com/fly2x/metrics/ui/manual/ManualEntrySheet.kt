package com.fly2x.metrics.ui.manual

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fly2x.metrics.data.manual.ManualEntry
import com.fly2x.metrics.ui.components.PrimaryActionButton

/**
 * 手动补录弹层：六项健康数值，留空表示不上传该项。
 * 早于 8:00 时「保存并同步」只保存不上传（由 ViewModel 提示）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualEntrySheet(
    entry: ManualEntry,
    targetDateLabel: String,
    canSync: Boolean,
    onDismiss: () -> Unit,
    onSave: (ManualEntry, Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var steps by remember(entry) { mutableStateOf(entry.steps?.toString().orEmpty()) }
    var sleepHours by remember(entry) { mutableStateOf(entry.sleepHours?.toString().orEmpty()) }
    var sleepQuality by remember(entry) { mutableStateOf(entry.sleepQuality?.toString().orEmpty()) }
    var exerciseMinutes by remember(entry) { mutableStateOf(entry.exerciseMinutes?.toString().orEmpty()) }
    var caloriesBurn by remember(entry) { mutableStateOf(entry.caloriesBurn?.toString().orEmpty()) }
    var restingHeartRate by remember(entry) { mutableStateOf(entry.restingHeartRate?.toString().orEmpty()) }

    fun buildEntry(): ManualEntry = ManualEntry(
        steps = steps.trim().toIntOrNull(),
        sleepHours = sleepHours.trim().toDoubleOrNull(),
        sleepQuality = sleepQuality.trim().toDoubleOrNull(),
        exerciseMinutes = exerciseMinutes.trim().toIntOrNull(),
        caloriesBurn = caloriesBurn.trim().toIntOrNull(),
        restingHeartRate = restingHeartRate.trim().toDoubleOrNull(),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "手动补录",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "目标日期 $targetDateLabel · 只上传手动填写的项目，留空表示不上传",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            NumberField("步数", steps, "例如 9820", KeyboardType.Number) { steps = it }
            NumberField("睡眠时长（小时）", sleepHours, "例如 7.4", KeyboardType.Decimal) { sleepHours = it }
            NumberField("睡眠质量（评分）", sleepQuality, "例如 85", KeyboardType.Decimal) { sleepQuality = it }
            NumberField("运动时长（分钟）", exerciseMinutes, "例如 45", KeyboardType.Number) { exerciseMinutes = it }
            NumberField("消耗热量（千卡）", caloriesBurn, "例如 460", KeyboardType.Number) { caloriesBurn = it }
            NumberField("静息心率（bpm）", restingHeartRate, "例如 58", KeyboardType.Decimal) { restingHeartRate = it }

            Spacer(Modifier.height(4.dp))

            PrimaryActionButton(
                text = "保存并同步",
                subtitle = if (canSync) "保存后立即上传 $targetDateLabel 的数据" else "当前早于 8:00，只保存不上传",
                onClick = { onSave(buildEntry(), true) },
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = { onSave(buildEntry(), false) }) {
                    Text("仅保存")
                }
            }
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    placeholder: String,
    keyboardType: KeyboardType,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
    )
}
