package com.linzin.linzindeskclock.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.linzin.linzindeskclock.R

/**
 * 統一的啟動引導（Greeting）清單：
 * 整合手勢操作、版面切換、桌面小工具新增說明，以及條件式的直立小摺疊／舊版 Android 相容性提醒。
 */
@Composable
fun GreetingChecklistDialog(
    showDontShowAgain: Boolean = true,
    isClamshellDevice: Boolean = false,
    isLegacyAndroid: Boolean = false,
    onDismiss: (dontShowAgain: Boolean) -> Unit
) {
    var dontShowAgain by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { onDismiss(dontShowAgain) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.86f))
                .padding(horizontal = 24.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF1A1A20),
                border = BorderStroke(1.dp, Color(0xFF32323D)),
                modifier = Modifier.fillMaxWidth(0.92f)
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 22.dp, vertical = 18.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.greeting_title),
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )

                    // 1. 桌面小工具使用提醒
                    GreetingSectionCard(
                        badge = "WIDGET",
                        badgeColor = Color(0xFF81C7D4),
                        title = stringResource(R.string.greeting_widget_title),
                        description = stringResource(R.string.greeting_widget_desc)
                    )

                    // 2. 手勢操作速覽
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF23232B),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.tutorial_title),
                                color = Color(0xFF81C7D4),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            GreetingBullet(
                                label = stringResource(R.string.tutorial_single_tap_title),
                                detail = stringResource(R.string.tutorial_single_tap_desc)
                            )
                            GreetingBullet(
                                label = stringResource(R.string.tutorial_double_tap_title),
                                detail = stringResource(R.string.tutorial_double_tap_desc)
                            )
                            GreetingBullet(
                                label = stringResource(R.string.tutorial_two_finger_tap_title),
                                detail = stringResource(R.string.tutorial_two_finger_tap_desc)
                            )
                            GreetingBullet(
                                label = stringResource(R.string.tutorial_swipe_title),
                                detail = stringResource(R.string.tutorial_swipe_desc)
                            )
                        }
                    }

                    // 3. 多種版面說明
                    GreetingSectionCard(
                        badge = "LAYOUT",
                        badgeColor = Color(0xFF5DAC81),
                        title = stringResource(R.string.layout_tip_title),
                        description = stringResource(R.string.layout_tip_desc)
                    )

                    // 4. 條件式提示：直立小摺疊機
                    if (isClamshellDevice) {
                        GreetingSectionCard(
                            badge = "FLIP",
                            badgeColor = Color(0xFFE5B567),
                            title = stringResource(R.string.clamshell_notice_title),
                            description = stringResource(R.string.clamshell_notice_desc)
                        )
                    }

                    // 5. 條件式提示：Android 12 以下相容性
                    if (isLegacyAndroid) {
                        GreetingSectionCard(
                            badge = "ANDROID",
                            badgeColor = Color(0xFFE57373),
                            title = stringResource(R.string.legacy_android_dialog_title),
                            description = stringResource(R.string.legacy_android_dialog_desc)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // 底部操作列
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showDontShowAgain) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { dontShowAgain = !dontShowAgain }
                                    .padding(end = 8.dp)
                            ) {
                                Checkbox(
                                    checked = dontShowAgain,
                                    onCheckedChange = { dontShowAgain = it },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = Color(0xFF81C7D4),
                                        uncheckedColor = Color(0xFF8E8E98),
                                        checkmarkColor = Color(0xFF041E49)
                                    ),
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = stringResource(R.string.tutorial_do_not_show_again),
                                    color = Color(0xFFC8C8D2),
                                    fontSize = 13.sp
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        Surface(
                            onClick = { onDismiss(dontShowAgain) },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF81C7D4)
                        ) {
                            Text(
                                text = stringResource(R.string.tutorial_btn_close),
                                color = Color(0xFF041E49),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GreetingSectionCard(
    badge: String,
    badgeColor: Color,
    title: String,
    description: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF23232B),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = badge,
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = description,
                color = Color(0xFFB4B4C0),
                fontSize = 12.5.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun GreetingBullet(label: String, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "• $label",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = detail,
            color = Color(0xFFA8A8B4),
            fontSize = 12.5.sp
        )
    }
}
