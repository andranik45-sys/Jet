package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import kotlin.math.*
import kotlin.random.Random
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black
                ) {
                    SimScreen()
                }
            }
        }
    }
}

data class Vector3(var x: Float, var y: Float, var z: Float) {
    fun distanceTo(other: Vector3): Float {
        val dx = x - other.x
        val dy = y - other.y
        val dz = z - other.z
        return sqrt(dx*dx + dy*dy + dz*dz)
    }
}

data class Bogey(
    var pos: Vector3,
    var vel: Vector3,
    var active: Boolean = true,
    var lockedOnTimer: Float = 0f
)

data class Projectile(
    var pos: Vector3,
    var vel: Vector3,
    var age: Float = 0f
)

val HudGreen = Color(0xFF3DDC84)
val HudRed = Color(0xFFFF5252)
val SkyColor = Color(0xFF0F1722)
val GroundColor = Color(0xFF1E1711)

@Composable
fun SimScreen() {
    var pitch by remember { mutableFloatStateOf(0f) } // degrees
    var roll by remember { mutableFloatStateOf(0f) } // degrees
    var yaw by remember { mutableFloatStateOf(0f) } // degrees

    var altitude by remember { mutableFloatStateOf(5000f) }
    var speed by remember { mutableFloatStateOf(350f) }
    
    var throttle by remember { mutableFloatStateOf(0.5f) }
    var joystickX by remember { mutableFloatStateOf(0f) }
    var joystickY by remember { mutableFloatStateOf(0f) }

    var score by remember { mutableIntStateOf(0) }

    val camPos = remember { Vector3(0f, 5000f, 0f) }
    
    val bogeys = remember { mutableStateListOf<Bogey>() }
    val projectiles = remember { mutableStateListOf<Projectile>() }

    // Spawn some initial bogeys
    LaunchedEffect(Unit) {
        for (i in 0 until 10) {
            bogeys.add(
                Bogey(
                    pos = Vector3(
                        Random.nextFloat() * 10000 - 5000,
                        Random.nextFloat() * 2000 + 3000,
                        Random.nextFloat() * 10000 - 5000
                    ),
                    vel = Vector3(
                        Random.nextFloat() * 300 - 150,
                        Random.nextFloat() * 100 - 50,
                        Random.nextFloat() * 300 - 150
                    )
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        var lastTime = System.nanoTime()
        while (isActive) {
            withFrameNanos { time ->
                val dt = (time - lastTime) / 1_000_000_000f
                lastTime = time

                // Physics update
                val targetSpeed = throttle * 1200f
                speed += (targetSpeed - speed) * 1.5f * dt

                pitch += joystickY * -90f * dt
                pitch = pitch.coerceIn(-85f, 85f)
                
                roll += joystickX * 120f * dt
                
                // Roll dampening if no input
                if (abs(joystickX) < 0.05f) {
                    roll -= roll * 2f * dt
                }
                
                // Yaw is dependent on roll
                yaw -= (roll / 90f) * 60f * dt
                yaw %= 360f
                if (yaw < 0f) yaw += 360f

                // Movement
                val pitchRad = Math.toRadians(pitch.toDouble()).toFloat()
                val yawRad = Math.toRadians(yaw.toDouble()).toFloat()
                
                camPos.y += sin(pitchRad) * speed * dt
                altitude = camPos.y
                
                val flatSpeed = cos(pitchRad) * speed
                camPos.x += sin(yawRad) * flatSpeed * dt
                camPos.z += cos(yawRad) * flatSpeed * dt

                // Update Bogeys
                val bIter = bogeys.iterator()
                while (bIter.hasNext()) {
                    val b = bIter.next()
                    b.pos.x += b.vel.x * dt
                    b.pos.y += b.vel.y * dt
                    b.pos.z += b.vel.z * dt
                    
                    // Wrap around if too far
                    if (b.pos.distanceTo(camPos) > 30000f) {
                        b.pos.x = camPos.x + Random.nextFloat() * 20000 - 10000
                        b.pos.z = camPos.z + Random.nextFloat() * 20000 - 10000
                        b.pos.y = camPos.y + Random.nextFloat() * 5000 - 2500
                    }
                }

                // Update Projectiles and hit detection
                val pIter = projectiles.iterator()
                while (pIter.hasNext()) {
                    val p = pIter.next()
                    p.age += dt
                    p.pos.x += p.vel.x * dt
                    p.pos.y += p.vel.y * dt
                    p.pos.z += p.vel.z * dt
                    
                    if (p.age > 4f) {
                        pIter.remove()
                        continue
                    }

                    var hit = false
                    val hitIter = bogeys.iterator()
                    while (hitIter.hasNext()) {
                        val b = hitIter.next()
                        if (b.pos.distanceTo(p.pos) < 600f) { // Collision radius
                            hit = true
                            hitIter.remove()
                            score += 100
                            break
                        }
                    }
                    if (hit) {
                        pIter.remove()
                    }
                }

                // Respawn bogeys if destroyed
                if (bogeys.size < 10) {
                    bogeys.add(
                        Bogey(
                            pos = Vector3(
                                camPos.x + Random.nextFloat() * 15000 - 7500,
                                camPos.y + Random.nextFloat() * 4000 - 2000,
                                camPos.z + Random.nextFloat() * 15000 - 7500
                            ),
                            vel = Vector3(
                                Random.nextFloat() * 400 - 200,
                                Random.nextFloat() * 100,
                                Random.nextFloat() * 400 - 200
                            )
                        )
                    )
                }
            }
        }
    }

    val screenFire: () -> Unit = {
        val pitchRad = Math.toRadians(pitch.toDouble()).toFloat()
        val yawRad = Math.toRadians(yaw.toDouble()).toFloat()
        
        val projSpeed = speed + 2500f // Missiles fly faster than aircraft
        
        val vx = sin(yawRad) * cos(pitchRad) * projSpeed
        val vy = sin(pitchRad) * projSpeed
        val vz = cos(yawRad) * cos(pitchRad) * projSpeed
        
        projectiles.add(
            Projectile(
                pos = Vector3(camPos.x, camPos.y, camPos.z),
                vel = Vector3(vx, vy, vz)
            )
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val textMeasurer = rememberTextMeasurer()

        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f

            // 1. Draw Horizon
            drawWorldBackground(pitch, roll, cx, cy)

            // 2. Draw Pitch Ladder
            drawPitchLadder(pitch, roll, cx, cy, textMeasurer)

            // 3. Draw Bogeys and Projectiles (3D -> 2D)
            draw3DObjects(
                bogeys = bogeys.toList(),
                projectiles = projectiles.toList(),
                camPos = camPos, 
                pitch = pitch, 
                yaw = yaw, 
                roll = roll,
                cx = cx, 
                cy = cy, 
                textMeasurer = textMeasurer
            )

            // 4. Draw HUD Static Overlay (Speed, Alt, Heading)
            drawHUDOverlay(speed, altitude, yaw, score, textMeasurer, cx, cy)
        }

        // Controls Overlay
        ControlsOverlay(
            throttle = throttle,
            onThrottleChange = { throttle = it },
            onJoystickChangeX = { joystickX = it },
            onJoystickChangeY = { joystickY = it },
            onFire = screenFire
        )
    }
}

fun DrawScope.drawWorldBackground(pitch: Float, roll: Float, cx: Float, cy: Float) {
    clipRect {
        translate(left = cx, top = cy) {
            rotate(degrees = -roll, pivot = Offset.Zero) {
                // Pitch translation: every degree of pitch shifts the horizon by X pixels
                val pitchShift = pitch * 10f 
                translate(left = 0f, top = pitchShift) {
                    // Sky
                    drawRect(
                        color = SkyColor,
                        topLeft = Offset(-size.width * 2, -size.height * 2),
                        size = Size(size.width * 4, size.height * 2)
                    )
                    // Ground
                    drawRect(
                        color = GroundColor,
                        topLeft = Offset(-size.width * 2, 0f),
                        size = Size(size.width * 4, size.height * 2)
                    )
                    
                    // Horizon line
                    drawLine(
                        color = HudGreen.copy(alpha = 0.5f),
                        start = Offset(-size.width * 2, 0f),
                        end = Offset(size.width * 2, 0f),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
        }
    }
}

fun DrawScope.drawPitchLadder(pitch: Float, roll: Float, cx: Float, cy: Float, textMeasurer: androidx.compose.ui.text.TextMeasurer) {
    val pixelsPerDegree = 10f
    
    translate(left = cx, top = cy) {
        rotate(degrees = -roll, pivot = Offset.Zero) {
            val nearest10 = (pitch / 10f).roundToInt() * 10
            
            for (i in -5..5) {
                val ladderPitch = nearest10 + (i * 10)
                if (ladderPitch == 0) continue // Horizon already drawn
                
                val yOffset = (pitch - ladderPitch) * pixelsPerDegree
                val lineLength = if (ladderPitch > 0) 120f else 60f
                
                translate(left = 0f, top = yOffset) {
                    // Small simplification: no dashed line native support here, just drawing solid segments
                    if (ladderPitch > 0) {
                        drawLine(color = HudGreen, start = Offset(-lineLength, 0f), end = Offset(-40f, 0f), strokeWidth = 2.dp.toPx())
                        drawLine(color = HudGreen, start = Offset(40f, 0f), end = Offset(lineLength, 0f), strokeWidth = 2.dp.toPx())
                    } else {
                        // Drawing fake dashes manually for negative pitch
                        var seg = -lineLength
                        while (seg < -40f) {
                            drawLine(color = HudGreen, start = Offset(seg, 0f), end = Offset(seg + 10f, 0f), strokeWidth = 2.dp.toPx())
                            seg += 15f
                        }
                        seg = 40f
                        while (seg < lineLength) {
                            drawLine(color = HudGreen, start = Offset(seg, 0f), end = Offset(seg + 10f, 0f), strokeWidth = 2.dp.toPx())
                            seg += 15f
                        }
                    }

                    // Downward tick
                    val tickDir = if (ladderPitch > 0) 20f else -20f
                    drawLine(color = HudGreen, start = Offset(-lineLength, 0f), end = Offset(-lineLength, tickDir), strokeWidth = 2.dp.toPx())
                    drawLine(color = HudGreen, start = Offset(lineLength, 0f), end = Offset(lineLength, tickDir), strokeWidth = 2.dp.toPx())
                    
                    // Text
                    drawText(textMeasurer = textMeasurer, text = "$ladderPitch", topLeft = Offset(lineLength + 10f, -10f), style = TextStyle(color = HudGreen, fontSize = 12.sp))
                    drawText(textMeasurer = textMeasurer, text = "$ladderPitch", topLeft = Offset(-lineLength - 30f, -10f), style = TextStyle(color = HudGreen, fontSize = 12.sp))
                }
            }
        }
    }
}

fun DrawScope.draw3DObjects(
    bogeys: List<Bogey>,
    projectiles: List<Projectile>,
    camPos: Vector3,
    pitch: Float, yaw: Float, roll: Float,
    cx: Float, cy: Float,
    textMeasurer: androidx.compose.ui.text.TextMeasurer
) {
    val fov = size.height * 0.8f // Projection scalar
    
    val pRad = Math.toRadians(-pitch.toDouble()).toFloat()
    val yRad = Math.toRadians(-yaw.toDouble()).toFloat()
    val rRad = Math.toRadians(-roll.toDouble()).toFloat()
    
    val cosY = cos(yRad); val sinY = sin(yRad)
    val cosP = cos(pRad); val sinP = sin(pRad)
    val cosR = cos(rRad); val sinR = sin(rRad)

    // Draw Targets (Bogeys)
    for (b in bogeys) {
        val dx = b.pos.x - camPos.x
        val dy = b.pos.y - camPos.y
        val dz = b.pos.z - camPos.z

        // Yaw
        val x1 = dx * cosY - dz * sinY
        val z1 = dx * sinY + dz * cosY
        // Pitch
        val y2 = dy * cosP - z1 * sinP
        val z2 = dy * sinP + z1 * cosP
        // Roll
        val x3 = x1 * cosR - y2 * sinR
        val y3 = x1 * sinR + y2 * cosR

        if (z2 > 0) { // In front of camera
            val screenX = x3 / z2 * fov
            val screenY = y3 / z2 * fov // y3 is up, subtract from cy
            
            val canvasX = cx + screenX
            val canvasY = cy - screenY
            
            val dist = sqrt(dx*dx + dy*dy + dz*dz)
            val boxSize = (10000f / dist).coerceIn(20f, 100f)
            
            val color = if (dist < 5000f) HudRed else HudGreen
            
            drawRect(
                color = color,
                topLeft = Offset(canvasX - boxSize/2, canvasY - boxSize/2),
                size = Size(boxSize, boxSize),
                style = Stroke(width = 2.dp.toPx())
            )
            
            // X icon inside the box
            drawLine(color = color, start = Offset(canvasX - boxSize/4, canvasY - boxSize/4), end = Offset(canvasX + boxSize/4, canvasY + boxSize/4), strokeWidth = 1.dp.toPx())
            drawLine(color = color, start = Offset(canvasX + boxSize/4, canvasY - boxSize/4), end = Offset(canvasX - boxSize/4, canvasY + boxSize/4), strokeWidth = 1.dp.toPx())
            
            drawText(
                textMeasurer = textMeasurer,
                text = "${dist.roundToInt()}m",
                topLeft = Offset(canvasX + boxSize/2 + 5f, canvasY - boxSize/2),
                style = TextStyle(color = color, fontSize = 12.sp)
            )
        }
    }

    // Draw Projectiles
    for (p in projectiles) {
        val dx = p.pos.x - camPos.x
        val dy = p.pos.y - camPos.y
        val dz = p.pos.z - camPos.z
        
        val x1 = dx * cosY - dz * sinY
        val z1 = dx * sinY + dz * cosY
        val y2 = dy * cosP - z1 * sinP
        val z2 = dy * sinP + z1 * cosP
        val x3 = x1 * cosR - y2 * sinR
        val y3 = x1 * sinR + y2 * cosR

        if (z2 > 0) {
            val screenX = x3 / z2 * fov
            val screenY = y3 / z2 * fov
            
            val canvasX = cx + screenX
            val canvasY = cy - screenY
            
            val dist = sqrt(dx*dx + dy*dy + dz*dz)
            val size = (5000f / dist).coerceIn(2f, 10f)
            
            drawCircle(
                color = Color.Yellow,
                radius = size,
                center = Offset(canvasX, canvasY)
            )
        }
    }
}

fun DrawScope.drawHUDOverlay(speed: Float, alt: Float, yaw: Float, score: Int, textMeasurer: androidx.compose.ui.text.TextMeasurer, cx: Float, cy: Float) {
    // Reticle
    val rSize = 30f
    drawLine(color = HudGreen, start = Offset(cx - rSize, cy), end = Offset(cx - 10f, cy), strokeWidth = 2.dp.toPx())
    drawLine(color = HudGreen, start = Offset(cx + 10f, cy), end = Offset(cx + rSize, cy), strokeWidth = 2.dp.toPx())
    drawLine(color = HudGreen, start = Offset(cx, cy - rSize), end = Offset(cx, cy - 10f), strokeWidth = 2.dp.toPx())
    drawCircle(color = HudGreen, radius = 2f, center = Offset(cx, cy))

    // Velocity Vector
    drawCircle(color = HudGreen, style = Stroke(width = 2.dp.toPx()), radius = 15f, center = Offset(cx, cy + 50f))
    drawLine(color = HudGreen, start = Offset(cx - 15f, cy + 50f), end = Offset(cx - 25f, cy + 50f), strokeWidth = 2.dp.toPx())
    drawLine(color = HudGreen, start = Offset(cx + 15f, cy + 50f), end = Offset(cx + 25f, cy + 50f), strokeWidth = 2.dp.toPx())
    drawLine(color = HudGreen, start = Offset(cx, cy + 35f), end = Offset(cx, cy + 25f), strokeWidth = 2.dp.toPx())

    val tapeWidth = 80f
    val tapeHeight = 400f
    
    // Left Tape (Speed)
    val leftOffset = 40f
    drawRect(color = Color(0x44000000), topLeft = Offset(leftOffset, cy - tapeHeight/2), size = Size(tapeWidth, tapeHeight))
    drawLine(color = HudGreen, start = Offset(leftOffset + tapeWidth, cy - tapeHeight/2), end = Offset(leftOffset + tapeWidth, cy + tapeHeight/2), strokeWidth = 2.dp.toPx())
    drawText(textMeasurer = textMeasurer, text = "SPD", topLeft = Offset(leftOffset + 10f, cy - tapeHeight/2 - 25f), style = TextStyle(color = HudGreen, fontWeight = FontWeight.Bold))
    
    clipRect(left = leftOffset, top = cy - tapeHeight/2, right = leftOffset + tapeWidth, bottom = cy + tapeHeight/2) {
        val nearest50 = (speed / 50f).roundToInt() * 50
        for (i in -4..4) {
            val tickSpd = nearest50 + i * 50
            if (tickSpd < 0) continue
            val yOffset = (speed - tickSpd) * 2f
            val yLines = cy + yOffset
            drawLine(color = HudGreen, start = Offset(leftOffset + tapeWidth - 15f, yLines), end = Offset(leftOffset + tapeWidth, yLines), strokeWidth = 2.dp.toPx())
            drawText(textMeasurer = textMeasurer, text = "$tickSpd", topLeft = Offset(leftOffset + 10f, yLines - 10f), style = TextStyle(color = HudGreen))
        }
    }
    
    // Alt Tape (Right)
    val rightOffset = size.width - 40f - tapeWidth
    drawRect(color = Color(0x44000000), topLeft = Offset(rightOffset, cy - tapeHeight/2), size = Size(tapeWidth, tapeHeight))
    drawLine(color = HudGreen, start = Offset(rightOffset, cy - tapeHeight/2), end = Offset(rightOffset, cy + tapeHeight/2), strokeWidth = 2.dp.toPx())
    drawText(textMeasurer = textMeasurer, text = "ALT", topLeft = Offset(rightOffset + 10f, cy - tapeHeight/2 - 25f), style = TextStyle(color = HudGreen, fontWeight = FontWeight.Bold))
    
    clipRect(left = rightOffset, top = cy - tapeHeight/2, right = rightOffset + tapeWidth, bottom = cy + tapeHeight/2) {
        val nearest500 = (alt / 500f).roundToInt() * 500
        for (i in -4..4) {
            val tickAlt = nearest500 + i * 500
            val yOffset = (alt - tickAlt) * 0.2f
            val yLines = cy + yOffset
            drawLine(color = HudGreen, start = Offset(rightOffset, yLines), end = Offset(rightOffset + 15f, yLines), strokeWidth = 2.dp.toPx())
            drawText(textMeasurer = textMeasurer, text = "$tickAlt", topLeft = Offset(rightOffset + 25f, yLines - 10f), style = TextStyle(color = HudGreen))
        }
    }
    
    // Current Alt & Speed Indicator boxes
    drawRect(color = Color.Black, topLeft = Offset(leftOffset-5f, cy-15f), size = Size(tapeWidth+10f, 30f))
    drawRect(color = HudGreen, topLeft = Offset(leftOffset-5f, cy-15f), size = Size(tapeWidth+10f, 30f), style = Stroke(width = 2.dp.toPx()))
    drawText(textMeasurer = textMeasurer, text = "${speed.roundToInt()}", topLeft = Offset(leftOffset + 15f, cy - 10f), style = TextStyle(color = HudGreen, fontWeight = FontWeight.Bold))

    drawRect(color = Color.Black, topLeft = Offset(rightOffset-5f, cy-15f), size = Size(tapeWidth+10f, 30f))
    drawRect(color = HudGreen, topLeft = Offset(rightOffset-5f, cy-15f), size = Size(tapeWidth+10f, 30f), style = Stroke(width = 2.dp.toPx()))
    drawText(textMeasurer = textMeasurer, text = "${alt.roundToInt()}", topLeft = Offset(rightOffset + 15f, cy - 10f), style = TextStyle(color = HudGreen, fontWeight = FontWeight.Bold))

    // Heading Tape (Top)
    val headingWidth = 300f
    val headingHeight = 40f
    val topOffset = 60f
    
    drawRect(color = Color(0x44000000), topLeft = Offset(cx - headingWidth/2, topOffset), size = Size(headingWidth, headingHeight))
    drawLine(color = HudGreen, start = Offset(cx - headingWidth/2, topOffset + headingHeight), end = Offset(cx + headingWidth/2, topOffset + headingHeight), strokeWidth = 2.dp.toPx())
    
    clipRect(left = cx - headingWidth/2, top = topOffset, right = cx + headingWidth/2, bottom = topOffset + headingHeight) {
        val nearest10 = (yaw / 10f).roundToInt() * 10
        for (i in -15..15) {
            var tickHdg = nearest10 + i * 10
            val hdgDistance = (yaw - (nearest10 + i * 10))
            
            while(tickHdg < 0) tickHdg += 360
            while(tickHdg >= 360) tickHdg -= 360
            
            val xOffset = cx - hdgDistance * 5f
            val isMajor = tickHdg % 30 == 0
            val tickLen = if (isMajor) 15f else 8f
            
            drawLine(color = HudGreen, start = Offset(xOffset, topOffset + headingHeight), end = Offset(xOffset, topOffset + headingHeight - tickLen), strokeWidth = 2.dp.toPx())
            if (isMajor) {
                val txt = when(tickHdg) {
                    0 -> "N"; 90 -> "E"; 180 -> "S"; 270 -> "W"
                    else -> "${tickHdg / 10}"
                }
                drawText(textMeasurer = textMeasurer, text = txt, topLeft = Offset(xOffset - 5f, topOffset + 5f), style = TextStyle(color = HudGreen, fontSize = 12.sp))
            }
        }
    }
    drawLine(color = HudGreen, start = Offset(cx, topOffset + headingHeight), end = Offset(cx, topOffset + headingHeight + 10f), strokeWidth = 3.dp.toPx())

    // Score
    drawText(
        textMeasurer = textMeasurer,
        text = "SCORE: $score",
        topLeft = Offset(40f, 40f),
        style = TextStyle(color = HudGreen, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    )
}

@Composable
fun ControlsOverlay(
    throttle: Float,
    onThrottleChange: (Float) -> Unit,
    onJoystickChangeX: (Float) -> Unit,
    onJoystickChangeY: (Float) -> Unit,
    onFire: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        
        // Virtual Joystick (Left)
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(32.dp)
                .size(150.dp)
                .clip(CircleShape)
                .background(Color(0x33FFFFFF))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { },
                        onDragEnd = { onJoystickChangeX(0f); onJoystickChangeY(0f) },
                        onDragCancel = { onJoystickChangeX(0f); onJoystickChangeY(0f) }
                    ) { change, dragAmount ->
                        change.consume()
                        val rad = size.width / 2f
                        val loc = change.position
                        val nx = ((loc.x - rad) / rad).coerceIn(-1f, 1f)
                        val ny = ((loc.y - rad) / rad).coerceIn(-1f, 1f)
                        onJoystickChangeX(nx)
                        onJoystickChangeY(ny) 
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(HudGreen.copy(alpha = 0.5f))
            )
        }

        // Fire Button and Throttle (Right)
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(32.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Box(
                modifier = Modifier
                    .padding(end = 32.dp)
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(HudRed.copy(alpha = 0.6f))
                    .border(2.dp, HudRed, CircleShape)
                    .clickable { onFire() },
                contentAlignment = Alignment.Center
            ) {
                Text("FIRE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }

            Column(
                modifier = Modifier.height(200.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("THR", color = HudGreen, fontWeight = FontWeight.Bold)
                Slider(
                    value = throttle,
                    onValueChange = onThrottleChange,
                    valueRange = 0.1f..1f,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    colors = SliderDefaults.colors(
                        thumbColor = HudGreen,
                        activeTrackColor = HudGreen.copy(alpha = 0.5f),
                        inactiveTrackColor = Color.DarkGray
                    )
                )
            }
        }
    }
}
