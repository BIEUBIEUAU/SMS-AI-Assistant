package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.SectionCard

@Composable
fun GuideScreen(
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Hướng dẫn & Bảo mật",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Tối ưu cho Xiaomi Mi 11 Lite 5G (Android 11+ / MIUI / HyperOS)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Creator Program Compliant Mode Notice
        item {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Chế độ an toàn Google Play Creator Program",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Phiên bản hiện tại KHÔNG khai báo quyền RECEIVE_SMS, READ_SMS hay SEND_SMS vì các quyền này bị cấm trên Google Play Creator Program. Thay vào đó, ứng dụng hỗ trợ nhận nội dung qua Chia sẻ (Share), kiểm tra số được phép, gọi Groq AI ≤170 ký tự và mở ứng dụng Tin nhắn (smsto:) để bạn xác nhận gửi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        item {
            GuideStepCard(
                icon = Icons.Outlined.Key,
                step = "Bước 1 • Lấy Groq API Key miễn phí",
                bullets = listOf(
                    "Mở trình duyệt truy cập console.groq.com và đăng nhập.",
                    "Vào mục API Keys → nhấn Create API Key và sao chép khóa bắt đầu bằng gsk_...",
                    "Quay lại tab Cài đặt của ứng dụng → dán API Key và nhấn Lưu API Key.",
                    "Nhấn Kiểm tra kết nối AI để xác nhận hoạt động và đo tốc độ phản hồi."
                )
            )
        }

        item {
            GuideStepCard(
                icon = Icons.Outlined.Share,
                step = "Bước 2 • Thêm số SIM 1 & trả lời tin nhắn",
                bullets = listOf(
                    "Trong tab Cài đặt → Số điện thoại được phép → thêm số bạn cho phép hỏi (hỗ trợ cả 09... và +84...).",
                    "Khi có SMS gửi đến Xiaomi Mi 11 Lite 5G, mở tin nhắn → nhấn giữ nội dung → chọn Chia sẻ (hoặc Sao chép) vào SMS AI Assistant.",
                    "Ứng dụng tự kiểm tra số gửi, gọi Groq AI tiếng Việt tối đa 170 ký tự và tự rút gọn nếu vượt quá.",
                    "Nhấn Mở Tin nhắn để chuyển sang ứng dụng SMS mặc định với người nhận & nội dung đã điền sẵn."
                )
            )
        }

        item {
            GuideStepCard(
                icon = Icons.Outlined.BatteryChargingFull,
                step = "Bước 3 • Cài đặt trên Xiaomi Mi 11 Lite 5G",
                bullets = listOf(
                    "Vào Cài đặt máy → Ứng dụng → Quản lý ứng dụng → SMS AI Assistant.",
                    "Bật Tự khởi chạy (Autostart) để ứng dụng luôn sẵn sàng khi bạn chia sẻ tin nhắn.",
                    "Trong Tiết kiệm pin (Battery saver) → chọn Không hạn chế (No restrictions).",
                    "Kéo màn hình đa nhiệm (Recents), nhấn giữ thẻ ứng dụng và bấm biểu tượng Ổ khóa để hạn chế MIUI/HyperOS đóng tiến trình."
                )
            )
        }

        item {
            GuideStepCard(
                icon = Icons.Outlined.PhoneAndroid,
                step = "Lưu ý SIM kép & chi phí SMS",
                bullets = listOf(
                    "Khi nhấn Mở Tin nhắn trên Xiaomi Mi 11 Lite 5G, bạn có thể chọn đúng SIM 1 trước khi bấm Gửi.",
                    "Tiếng Việt có dấu (UCS-2) có giới hạn 70 ký tự mỗi tin chuẩn; từ 71–134 ký tự là 2 tin, 135–170 ký tự là 3 tin. Bạn có thể kéo thanh trượt độ dài xuống 70 hoặc 134 ký tự trong Cài đặt nếu muốn tiết kiệm cước SMS.",
                    "Model mặc định llama-3.3-70b-versatile và llama-3.1-8b-instant đều hỗ trợ gói miễn phí Groq."
                )
            )
        }

        item {
            GuideStepCard(
                icon = Icons.Outlined.Security,
                step = "Bảo mật được tích hợp sẵn",
                bullets = listOf(
                    "Groq API Key được mã hóa bằng Android Keystore AES-256-GCM ngay trên thiết bị, không ghi cứng trong mã nguồn và không bật sao lưu đám mây (allowBackup=false).",
                    "Bộ nhớ lịch sử Room lưu hoàn toàn cục bộ trên điện thoại; không ghi nội dung SMS hay API Key ra Logcat.",
                    "Bộ lọc allowlist chặn số lạ và chống lặp SHA-256 ngăn gửi trùng lặp liên tục."
                )
            )
        }

        item {
            SectionCard {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Nếu bạn muốn bật chế độ tự động nhận và gửi SMS nền hoàn toàn (dành riêng cho APK cài thủ công cá nhân, không đăng lên Google Play Creator Program), hãy xác nhận lại trong khung chat để bổ sung trình nhận SMS nền và Foreground Service.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun GuideStepCard(
    icon: ImageVector,
    step: String,
    bullets: List<String>
) {
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = step,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                bullets.forEach { bullet ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = bullet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
