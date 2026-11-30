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
import androidx.compose.ui.unit.sp

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun ManualFocusSheet(value: Float, maximum: Float, sharpness: Double, peak: Double,
                     confirmed: Boolean, error: String?, onDistance: (Float) -> Unit,
                     onApply: () -> Boolean, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, scrimColor = Color.Transparent, dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("수동 표면 초점", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(if (value == 0f) "무한대" else "%.2f D".format(value))
            }
            Text("자동초점 실패 후에도 직접 맞출 수 있습니다.", fontSize = 12.sp)
            Slider(value = value.coerceIn(0f, maximum), onValueChange = onDistance,
                valueRange = 0f..maximum,
                modifier = Modifier.semantics { contentDescription = "수동 초점 거리" })
            val step = FocusLockPolicy.fineStep(maximum)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { onDistance((value-step).coerceAtLeast(0f)) }, Modifier.weight(1f).height(40.dp)) { Text("먼 쪽 −") }
                OutlinedButton(onClick = { onDistance((value+step).coerceAtMost(maximum)) }, Modifier.weight(1f).height(40.dp)) { Text("가까운 쪽 +") }
            }
            Text("영역 선명도 %.1f · 이번 최고 %.1f".format(sharpness, peak),
                style = MaterialTheme.typography.bodySmall)
            Text("같은 위치·같은 빛의 상대값입니다. 반사·노이즈에도 변합니다.",
                style = MaterialTheme.typography.bodySmall)
            Text(if (confirmed) "수동 초점 적용 확인됨" else "원하는 위치를 선택하고 적용해주세요",
                color = if (confirmed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(onClick = { if (onApply()) onDismiss() }, Modifier.fillMaxWidth()) { Text("적용하고 닫기") }
        }
    }
}
