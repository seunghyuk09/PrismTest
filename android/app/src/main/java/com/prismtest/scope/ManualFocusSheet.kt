package com.prismtest.scope

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun ManualFocusSheet(value: Float, maximum: Float, sharpness: Double, peak: Double,
                     confirmed: Boolean, error: String?, onDistance: (Float) -> Unit,
                     onApply: () -> Boolean, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, scrimColor = Color.Transparent,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("수동 표면 초점", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("자동초점이 실패해도 조절할 수 있습니다. 프리즘 모서리나 표면의 작은 선을 보면서 맞춰주세요.",
                style = MaterialTheme.typography.bodySmall)
            Text(if (value == 0f) "초점 위치: 무한대" else "초점 위치: %.2f D".format(value))
            Slider(value = value.coerceIn(0f, maximum), onValueChange = onDistance,
                valueRange = 0f..maximum,
                modifier = Modifier.semantics { contentDescription = "수동 초점 거리" })
            val step = FocusLockPolicy.fineStep(maximum)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { onDistance((value-step).coerceAtLeast(0f)) }, Modifier.weight(1f)) { Text("먼 쪽 −") }
                OutlinedButton(onClick = { onDistance((value+step).coerceAtMost(maximum)) }, Modifier.weight(1f)) { Text("가까운 쪽 +") }
            }
            Text("영역 선명도 %.1f · 이번 최고 %.1f".format(sharpness, peak),
                style = MaterialTheme.typography.bodySmall)
            Text("선명도는 같은 위치·같은 빛에서 상대 비교하는 보조값입니다. 반사광과 노이즈에도 영향을 받습니다.",
                style = MaterialTheme.typography.bodySmall)
            Text(if (confirmed) "수동 초점 적용 확인됨" else "원하는 위치를 선택하고 적용해주세요",
                color = if (confirmed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(onClick = { if (onApply()) onDismiss() }, Modifier.fillMaxWidth()) { Text("적용하고 닫기") }
        }
    }
}
