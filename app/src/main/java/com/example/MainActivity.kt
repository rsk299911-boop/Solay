package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.ZoyaService
import com.example.service.ZoyaState
import com.example.ui.theme.MyApplicationTheme
import com.google.accompanist.permissions.*
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalPermissionsApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val permissions = mutableListOf(
                    Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.READ_CONTACTS,
                    Manifest.permission.CALL_PHONE
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissions.add(Manifest.permission.POST_NOTIFICATIONS)
                }

                val multiplePermissionsState = rememberMultiplePermissionsState(permissions)

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF0A0A10)
                ) {
                    if (multiplePermissionsState.allPermissionsGranted) {
                        // Start service if not already started
                        LaunchedEffect(Unit) {
                            val intent = Intent(this@MainActivity, ZoyaService::class.java)
                            startForegroundService(intent)
                        }
                        ZoyaMainScreen()
                    } else {
                        PermissionsOnboardingScreen(multiplePermissionsState)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun PermissionsOnboardingScreen(multiplePermissionsState: MultiplePermissionsState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Welcome to Zoya",
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "I need a few permissions to help you control your device, make calls, and listen to your voice. Turn them on, won't you?",
            color = Color.LightGray,
            fontSize = 16.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = { multiplePermissionsState.launchMultiplePermissionRequest() },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE91E63))
        ) {
            Text("Grant Permissions", color = Color.White)
        }
    }
}

@Composable
fun ZoyaMainScreen() {
    val zoyaState by ZoyaService.zoyaState.collectAsState()
    val micAmplitude by ZoyaService.micAmplitude.collectAsState()
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050508)),
        contentAlignment = Alignment.Center
    ) {
        ZoyaOrb(state = zoyaState, amplitude = micAmplitude)
        
        Text(
            text = when(zoyaState) {
                ZoyaState.IDLE -> "Zoya is sleeping..."
                ZoyaState.LISTENING -> "Listening..."
                ZoyaState.THINKING -> "Thinking..."
                ZoyaState.SPEAKING -> "Speaking..."
                ZoyaState.ERROR -> "Connection Error"
            },
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 18.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 64.dp)
        )
    }
}

@Composable
fun ZoyaOrb(state: ZoyaState, amplitude: Float) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_anim")
    
    val breathing by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathing"
    )

    val spinning by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spinning"
    )

    val targetRadius = when(state) {
        ZoyaState.IDLE -> 100f * breathing
        ZoyaState.LISTENING -> 120f + (amplitude / 100f).coerceIn(0f, 50f)
        ZoyaState.THINKING -> 110f
        ZoyaState.SPEAKING -> 130f + (amplitude / 50f).coerceIn(0f, 80f)
        ZoyaState.ERROR -> 100f
    }

    val animatedRadius by animateFloatAsState(
        targetValue = targetRadius,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "radius"
    )

    val color = when(state) {
        ZoyaState.IDLE -> Color(0xFF673AB7) // Deep Purple
        ZoyaState.LISTENING -> Color(0xFF2196F3) // Blue
        ZoyaState.THINKING -> Color(0xFFE91E63) // Pink
        ZoyaState.SPEAKING -> Color(0xFF00BCD4) // Cyan
        ZoyaState.ERROR -> Color.Red
    }

    Canvas(modifier = Modifier.size(300.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        
        // Inner glowing orb
        drawCircle(
            color = color.copy(alpha = 0.3f),
            radius = animatedRadius * 1.5f,
            center = center
        )
        
        drawCircle(
            color = color,
            radius = animatedRadius,
            center = center
        )

        // Outer ring
        if (state == ZoyaState.THINKING || state == ZoyaState.SPEAKING) {
            drawArc(
                color = Color.White.copy(alpha = 0.5f),
                startAngle = spinning,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(center.x - animatedRadius * 1.2f, center.y - animatedRadius * 1.2f),
                size = Size(animatedRadius * 2.4f, animatedRadius * 2.4f),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        
        if (state == ZoyaState.LISTENING || state == ZoyaState.SPEAKING) {
            // Draw waveforms around the orb
            val numLines = 36
            val radius = animatedRadius * 1.3f
            for (i in 0 until numLines) {
                val angle = (i * 360f / numLines) + spinning * 0.5f
                val rad = Math.toRadians(angle.toDouble())
                val ampLine = (amplitude / 20f).coerceIn(10f, 60f)
                val lineLength = if (i % 2 == 0) ampLine else ampLine * 0.6f
                
                val startX = center.x + (radius * cos(rad)).toFloat()
                val startY = center.y + (radius * sin(rad)).toFloat()
                
                val endX = center.x + ((radius + lineLength) * cos(rad)).toFloat()
                val endY = center.y + ((radius + lineLength) * sin(rad)).toFloat()
                
                drawLine(
                    color = color.copy(alpha = 0.8f),
                    start = Offset(startX, startY),
                    end = Offset(endX, endY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
