package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenDark
import com.example.ui.theme.ForestGreenSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RosePink
import com.example.ui.theme.RosePinkSoft
import com.example.ui.theme.SlateDark
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberSoft
import com.example.viewmodel.DashboardNotification
import com.example.viewmodel.DashboardNotificationType

@Composable
fun DashboardTopLeftNotification(
    notification: DashboardNotification?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = notification != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        notification?.let { notif ->
            val accentColor = when (notif.type) {
                DashboardNotificationType.PAYMENT_SUCCESS -> SuccessGreen
                DashboardNotificationType.ORDER_ADDED -> ForestGreen
                DashboardNotificationType.WARNING -> WarningAmber
            }
            val badgeBg = when (notif.type) {
                DashboardNotificationType.PAYMENT_SUCCESS -> ForestGreenSoft
                DashboardNotificationType.ORDER_ADDED -> RosePinkSoft
                DashboardNotificationType.WARNING -> WarningAmberSoft
            }
            val badgeTint = when (notif.type) {
                DashboardNotificationType.PAYMENT_SUCCESS -> ForestGreenDark
                DashboardNotificationType.ORDER_ADDED -> ForestGreen
                DashboardNotificationType.WARNING -> WarningAmber
            }
            val icon = when (notif.type) {
                DashboardNotificationType.PAYMENT_SUCCESS -> Icons.Rounded.CheckCircle
                DashboardNotificationType.ORDER_ADDED -> Icons.Rounded.ShoppingBag
                DashboardNotificationType.WARNING -> Icons.Rounded.CloudUpload
            }

            Surface(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp),
                color = PureWhite,
                shadowElevation = 10.dp,
                border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .widthIn(min = 240.dp, max = 360.dp)
                    .testTag("dashboard_top_left_notification")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(badgeBg, RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = notif.title,
                            tint = badgeTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = notif.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = SlateDark,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (notif.amountLabel.isNotBlank()) {
                                Surface(
                                    color = if (notif.type == DashboardNotificationType.ORDER_ADDED) {
                                        RosePinkSoft
                                    } else {
                                        ForestGreenSoft
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = notif.amountLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = if (notif.type == DashboardNotificationType.ORDER_ADDED) {
                                            SlateDark
                                        } else {
                                            ForestGreenDark
                                        },
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = notif.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup notifikasi",
                            tint = SlateMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
