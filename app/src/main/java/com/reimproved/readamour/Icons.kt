package com.reimproved.readamour

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** Small line icons keep the reader independent of the complete Material icon catalogue. */
object ReaderIcons {
    private fun icon(name: String, draw: PathBuilder.()->Unit)=ImageVector.Builder(name,24.dp,24.dp,24f,24f).apply {
        path(fill=null,stroke=SolidColor(Color.Black),strokeLineWidth=1.8f,strokeLineCap=StrokeCap.Round,strokeLineJoin=StrokeJoin.Round,pathBuilder=draw)
    }.build()
    val LibraryBooks=icon("LibraryBooks") { moveTo(4f,3f);lineTo(4f,21f);moveTo(8f,5f);lineTo(8f,21f);lineTo(20f,21f);lineTo(20f,5f);close();moveTo(12f,9f);lineTo(16f,9f);moveTo(12f,13f);lineTo(16f,13f) }
    val MenuBook=icon("MenuBook") { moveTo(3f,4f);curveTo(7f,3f,10f,4f,12f,6f);curveTo(14f,4f,17f,3f,21f,4f);lineTo(21f,20f);curveTo(17f,19f,14f,20f,12f,22f);curveTo(10f,20f,7f,19f,3f,20f);close();moveTo(12f,6f);lineTo(12f,22f) }
    val AutoStories=MenuBook
    val Bookmarks=icon("Bookmarks") { moveTo(6f,4f);lineTo(6f,21f);lineTo(12f,17f);lineTo(18f,21f);lineTo(18f,4f);close();moveTo(9f,1f);lineTo(21f,1f);lineTo(21f,17f) }
    val Translate=icon("Translate") { moveTo(2f,5f);lineTo(14f,5f);moveTo(8f,2f);lineTo(8f,5f);moveTo(12f,5f);curveTo(11f,11f,7f,15f,2f,17f);moveTo(5f,8f);curveTo(7f,12f,10f,14f,13f,15f);moveTo(13f,21f);lineTo(17.5f,10f);lineTo(22f,21f);moveTo(15f,17f);lineTo(20f,17f) }
    val Settings=icon("Settings") {
        for(i in 0..31){val a=i*Math.PI/16;val r=if(i%4 in 1..2)10.0 else 8.0;val x=(12+cos(a)*r).toFloat();val y=(12+sin(a)*r).toFloat();if(i==0)moveTo(x,y)else lineTo(x,y)};close()
        moveTo(16f,12f);curveTo(16f,17.3f,8f,17.3f,8f,12f);curveTo(8f,6.7f,16f,6.7f,16f,12f);close()
    }
    val Search=icon("Search") { moveTo(18f,10f);curveTo(18f,20.7f,2f,20.7f,2f,10f);curveTo(2f,-.7f,18f,-.7f,18f,10f);close();moveTo(16f,16f);lineTo(22f,22f) }
    val MoreHoriz=icon("MoreHoriz") { moveTo(5f,12f);lineTo(5.1f,12f);moveTo(12f,12f);lineTo(12.1f,12f);moveTo(19f,12f);lineTo(19.1f,12f) }
    val FormatSize=icon("FormatSize") { moveTo(3f,4f);lineTo(21f,4f);moveTo(12f,4f);lineTo(12f,21f);moveTo(8f,21f);lineTo(16f,21f);moveTo(3f,4f);lineTo(3f,8f);moveTo(21f,4f);lineTo(21f,8f) }
    val List=icon("List") { for(y in listOf(6f,12f,18f)){moveTo(3f,y);lineTo(3.2f,y);moveTo(8f,y);lineTo(21f,y)} }
    val ChevronLeft=icon("ChevronLeft") { moveTo(15f,4f);lineTo(7f,12f);lineTo(15f,20f) }
    val ChevronRight=icon("ChevronRight") { moveTo(9f,4f);lineTo(17f,12f);lineTo(9f,20f) }
    val DeleteOutline=icon("Delete") { moveTo(3f,6f);lineTo(21f,6f);moveTo(9f,6f);lineTo(9f,3f);lineTo(15f,3f);lineTo(15f,6f);moveTo(5f,6f);lineTo(6f,21f);lineTo(18f,21f);lineTo(19f,6f);moveTo(10f,10f);lineTo(10f,17f);moveTo(14f,10f);lineTo(14f,17f) }
    val Close=icon("Close") { moveTo(5f,5f);lineTo(19f,19f);moveTo(19f,5f);lineTo(5f,19f) }
}
