package com.reimproved.readamour

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

private val PressTint=Color(0xff6c5099)

/** Latch short taps long enough to be visible on E Ink without delaying the action. */
@Composable private fun Modifier.pressFeedback(
    source: MutableInteractionSource,
    enabled: Boolean=true,
    shape: Shape=RoundedCornerShape(8.dp)
): Modifier {
    var visible by remember(source){mutableStateOf(false)}
    LaunchedEffect(source,enabled) {
        visible=false
        if(!enabled)return@LaunchedEffect
        coroutineScope {
            val held=mutableSetOf<PressInteraction.Press>()
            var release: Job?=null
            source.interactions.collect { interaction ->
                when(interaction) {
                    is PressInteraction.Press -> {held.add(interaction);release?.cancel();visible=true}
                    is PressInteraction.Release -> {
                        held.remove(interaction.press)
                        if(held.isEmpty()) {release?.cancel();release=launch{delay(180);visible=false}}
                    }
                    is PressInteraction.Cancel -> {
                        held.remove(interaction.press)
                        if(held.isEmpty()){release?.cancel();visible=false}
                    }
                }
            }
        }
    }
    val active=visible&&enabled
    val scale by animateFloatAsState(if(active).97f else 1f,tween(if(active)70 else 110),label="buttonPress")
    return graphicsLayer {scaleX=scale;scaleY=scale}.drawWithContent {
        drawContent()
        if(active)drawOutline(shape.createOutline(size,layoutDirection,this),PressTint.copy(alpha=.24f))
    }
}

/** Keep click, drag cancellation and accessibility handling with Foundation. */
@Composable internal fun Modifier.feedbackClickable(
    enabled: Boolean=true,
    shape: Shape=RoundedCornerShape(8.dp),
    onClick: ()->Unit
): Modifier {
    val source=remember{MutableInteractionSource()}
    return pressFeedback(source,enabled,shape).clickable(
        interactionSource=source,indication=LocalIndication.current,enabled=enabled,onClick=onClick)
}

internal enum class ReaderButtonKind { Filled,Outlined,Tonal,Text }

@Composable internal fun ReaderButton(
    onClick: ()->Unit,
    modifier: Modifier=Modifier,
    enabled: Boolean=true,
    shape: Shape=ButtonDefaults.shape,
    colors: ButtonColors?=null,
    contentPadding: PaddingValues?=null,
    kind: ReaderButtonKind=ReaderButtonKind.Filled,
    content: @Composable RowScope.()->Unit
) {
    val source=remember{MutableInteractionSource()}
    val decorated=modifier.pressFeedback(source,enabled,shape)
    val padding=contentPadding ?: if(kind==ReaderButtonKind.Text)ButtonDefaults.TextButtonContentPadding else ButtonDefaults.ContentPadding
    when(kind) {
        ReaderButtonKind.Filled -> Button(onClick,decorated,enabled,shape=shape,
            colors=colors ?: ButtonDefaults.buttonColors(),contentPadding=padding,interactionSource=source,content=content)
        ReaderButtonKind.Outlined -> OutlinedButton(onClick,decorated,enabled,shape=shape,
            colors=colors ?: ButtonDefaults.outlinedButtonColors(),contentPadding=padding,interactionSource=source,content=content)
        ReaderButtonKind.Tonal -> FilledTonalButton(onClick,decorated,enabled,shape=shape,
            colors=colors ?: ButtonDefaults.filledTonalButtonColors(),contentPadding=padding,interactionSource=source,content=content)
        ReaderButtonKind.Text -> TextButton(onClick,decorated,enabled,shape=shape,
            colors=colors ?: ButtonDefaults.textButtonColors(),contentPadding=padding,interactionSource=source,content=content)
    }
}

@Composable internal fun ReaderIconButton(
    onClick: ()->Unit,modifier: Modifier=Modifier,enabled: Boolean=true,content: @Composable ()->Unit
) {
    val source=remember{MutableInteractionSource()}
    IconButton(onClick,modifier.pressFeedback(source,enabled,CircleShape),enabled,interactionSource=source,content=content)
}

@Composable internal fun ReaderFilterChip(
    selected: Boolean,onClick: ()->Unit,enabled: Boolean=true,label: @Composable ()->Unit
) {
    val source=remember{MutableInteractionSource()}
    FilterChip(selected,onClick,label,modifier=Modifier.pressFeedback(source,enabled,FilterChipDefaults.shape),
        enabled=enabled,interactionSource=source)
}

@Composable internal fun ReaderMenuItem(text: @Composable ()->Unit,onClick: ()->Unit) {
    val source=remember{MutableInteractionSource()}
    DropdownMenuItem(text,onClick,modifier=Modifier.pressFeedback(source,shape=RectangleShape),interactionSource=source)
}
