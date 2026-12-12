package app.runscope.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.runscope.mobile.data.Phase

/** Four side views of a stride. Coordinates are relative to the runner's hip. */
private val poses = listOf(
    intArrayOf(51, 14,19, 13,40, -18,14, -38,7, -10,3, 16,-16),
    intArrayOf(56, 14,16, 2,35, -10,18, -30,7, -16,7, 13,-11),
    intArrayOf(51, -2,22, -19,37, 17,12, 0,28, 8,11, -16,4),
    intArrayOf(45, -14,17, -35,12, 22,6, 19,28, 16,9, -18,4)
)

@Composable
internal fun StrideArt() {
    Column(Modifier.fillMaxWidth().background(Color(0xFF263F4D), RoundedCornerShape(20.dp))
        .padding(horizontal = 9.dp, vertical = 14.dp)) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(3.2f)) {
            val unit = size.width / 352f
            withTransform({ scale(unit, unit, Offset.Zero) }) {
                val pale = Color(0xFFA9C5CC)
                val front = Color(0xFFF1F6F3)
                val rear = Color(0xFF7FA4B1)
                val accent = Color(0xFFDBC893)
                for (i in 0..44) {
                    drawLine(pale.copy(alpha = .38f), Offset(8f*i,99f), Offset(8f*i, if (i%11 == 0) 105f else 101f), .7f)
                }
                drawLine(pale.copy(alpha=.4f), Offset(0f,96f), Offset(352f,96f), .8f)
                poses.forEachIndexed { i, p ->
                    drawPose(i, p, 44f + 88*i, front, rear, accent, Color(0xFF52646A))
                }
            }
        }
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            Phase.entries.forEach { Text(it.label, Modifier.weight(1f), color = Color(0xFFE0EBEF),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

@Composable
internal fun IllustratedPose(phase: Phase, tint: Color, modifier: Modifier, alternate: Boolean = false) {
    Canvas(modifier.background(Night)) {
        val unit = minOf(size.width / 92f, size.height / 108f)
        withTransform({
            translate(size.width/2, (size.height-108f*unit)/2)
            scale(unit, unit, Offset.Zero)
        }) {
            drawLine(Color(0xFF668994), Offset(-43f,96f), Offset(43f,96f), .65f)
            val pose = if (!alternate) poses[phase.ordinal] else poses[phase.ordinal].copyOf().apply {
                when (phase) {
                    Phase.LANDING -> this[3] += 6
                    Phase.BRAKING -> this[1] -= 4
                    Phase.PROPULSION -> this[3] += 5
                    Phase.RECOVERY -> this[4] += 8
                }
            }
            drawPose(phase.ordinal, pose, 0f, Color(0xFFEBF2F0), Color(0xFF7399A8), tint, tint)
        }
    }
}

private fun DrawScope.drawPose(i: Int, p: IntArray, x: Float, front: Color, rear: Color, accent: Color, line: Color) {
    val y = p[0].toFloat()
    fun point(dx: Int, dy: Int) = Offset(x+dx, y+dy)
    fun limb(from: Offset, to: Offset, color: Color, width: Float) =
        drawLine(color, from, to, width, StrokeCap.Round)
    val hip = point(0,0)
    val shoulder = point(5,-24)
    fun arm(dx: Int, dy: Int, color: Color) {
        val elbow = shoulder + Offset(dx.toFloat(),dy.toFloat())
        limb(shoulder, elbow, color, 5f)
        limb(elbow, elbow + if (dx > 0) Offset(11f,-11f) else Offset(11f,10f), color,4f)
    }
    fun leg(j: Int, color: Color, tilt: Int) {
        val knee = point(p[j],p[j+1])
        val foot = point(p[j+2],p[j+3])
        limb(hip,knee,color,8f)
        limb(knee,foot,color,5f)
        limb(foot, foot + Offset(if (tilt > 6) 5f else 9f,tilt.toFloat()),color,4.5f)
    }
    leg(5, rear, if (i<2) 8 else 3)
    arm(p[11], if (p[11]>0) 9 else 5, rear)
    limb(hip,shoulder,front,13f)
    limb(shoulder,point(8,-32),front,5.5f)
    drawCircle(front,7f,point(9,-36))
    leg(1,front, when (i) { 0,1 -> 2; 2 -> 6; else -> 9 })
    arm(p[9], if (p[9]>0) 10 else 7, rear)
    val knee = point(p[1],p[2])
    val ankle = point(p[3],p[4])
    limb(hip,knee,line,1.2f)
    limb(knee,ankle,line,1.2f)
    for (joint in listOf(hip,knee,ankle)) {
        drawCircle(Night,3.1f,joint)
        drawCircle(accent,2.1f,joint)
    }
}
