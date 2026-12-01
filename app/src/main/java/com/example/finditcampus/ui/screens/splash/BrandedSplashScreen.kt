package com.example.finditcampus.ui.screens.splash

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.finditcampus.R

@Composable
fun BrandedSplashScreen(
    modifier: Modifier = Modifier
) {
    val bgTop = Color(0xFF061E16)
    val bgMid = Color(0xFF0B3023)
    val bgBottom = Color(0xFF134A36)
    val mintAccent = Color(0xFF52E5A8)
    val softSage = Color(0xFFBEE5D3)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(bgTop, bgMid, bgBottom)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // Subtle decorative background shapes and soft radial glow
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * 0.44f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        mintAccent.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.55f
                ),
                center = center,
                radius = size.minDimension * 0.55f
            )

            drawCircle(
                color = mintAccent.copy(alpha = 0.08f),
                radius = size.minDimension * 0.38f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            drawCircle(
                color = Color.White.copy(alpha = 0.05f),
                radius = size.minDimension * 0.52f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            drawCircle(
                color = mintAccent.copy(alpha = 0.06f),
                radius = size.minDimension * 0.28f,
                center = Offset(size.width * 0.92f, size.height * 0.12f)
            )

            drawCircle(
                color = mintAccent.copy(alpha = 0.05f),
                radius = size.minDimension * 0.34f,
                center = Offset(size.width * 0.08f, size.height * 0.90f)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            // Hero icon medallion
            Box(
                modifier = Modifier
                    .size(132.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF196146),
                                Color(0xFF0C3627)
                            )
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        color = mintAccent.copy(alpha = 0.45f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                    contentDescription = "FindIt Campus Logo",
                    modifier = Modifier.size(104.dp)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Contrasting FindIt Campus typography
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        style = SpanStyle(
                            color = mintAccent,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp
                        )
                    ) {
                        append("FindIt")
                    }
                    withStyle(
                        style = SpanStyle(
                            color = Color(0xFFF4FBF8),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.4.sp
                        )
                    ) {
                        append(" Campus")
                    }
                }
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Lost it? Let's find it.",
                color = softSage,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.4.sp
            )
        }
    }
}
