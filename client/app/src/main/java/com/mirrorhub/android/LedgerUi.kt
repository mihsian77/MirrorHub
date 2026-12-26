package com.mirrorhub.android

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------- 基础排版件 ----------

@Composable
fun LedgerMasthead(modifier: Modifier = Modifier) {
    val p = LocalLedger.current
    Column(
        modifier.fillMaxWidth().background(p.bg).padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "MIRRORHUB",
                modifier = Modifier.weight(1f),
                color = p.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.1.sp,
            )
            Text(
                "ROUTE LEDGER",
                color = p.muted,
                fontFamily = LedgerMono,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
            )
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(p.frame))
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().height(0.75.dp).background(p.frame))
    }
}

@Composable
fun LedgerScreenHeading(
    title: String,
    number: Int,
    subtitle: String,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    numberLabel: String? = null,
) {
    val p = LocalLedger.current
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                title,
                modifier = Modifier.weight(1f),
                style = androidx.compose.material3.MaterialTheme.typography.displaySmall,
                color = p.text,
            )
            Text(
                numberLabel ?: "№ %02d / 05".format(number),
                modifier = Modifier.padding(bottom = 5.dp),
                color = p.muted,
                fontFamily = LedgerMono,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            subtitle,
            color = p.muted,
            fontFamily = LedgerMono,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )
        if (footer != null) {
            Spacer(Modifier.height(8.dp))
            footer()
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.frame))
    }
}

@Composable
fun LedgerSectionLabel(
    index: String? = null,
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    actionColor: Color? = null,
    onAction: (() -> Unit)? = null,
    caption: String? = null,
) {
    val p = LocalLedger.current
    Row(
        modifier.fillMaxWidth().height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Box(
                Modifier.size(20.dp).background(p.solid),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    index,
                    color = p.accentOnSolid,
                    fontFamily = LedgerMono,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = p.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        when {
            caption != null -> Text(caption, color = p.muted, fontSize = 10.sp)
            action != null && onAction != null -> LedgerLink(action, color = actionColor ?: p.blue, onClick = onAction)
        }
    }
}

@Composable
fun LedgerLink(
    text: String,
    modifier: Modifier = Modifier,
    color: Color? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val p = LocalLedger.current
    Text(
        text,
        modifier = modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 2.dp),
        color = (color ?: p.blue).let { if (enabled) it else p.faint },
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        textDecoration = TextDecoration.Underline,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun LedgerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 48.dp,
) {
    val p = LocalLedger.current
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(height),
        shape = RectangleShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = p.solid,
            contentColor = p.onSolid,
            disabledContainerColor = p.line2,
            disabledContentColor = p.faint,
        ),
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun LedgerOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 44.dp,
) {
    val p = LocalLedger.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(height),
        shape = RectangleShape,
        border = BorderStroke(1.dp, if (enabled) p.frame else p.line2),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = p.text,
            disabledContentColor = p.faint,
        ),
    ) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun LedgerTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    mono: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    password: Boolean = false,
    fontSize: Int = if (mono) 12 else 13,
) {
    val p = LocalLedger.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        placeholder = {
            Text(
                placeholder,
                fontSize = 11.sp,
                color = p.faint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        singleLine = singleLine,
        maxLines = maxLines,
        textStyle = TextStyle(
            fontFamily = if (mono) LedgerMono else LedgerSans,
            fontSize = fontSize.sp,
            lineHeight = (fontSize + 5).sp,
            color = p.text,
        ),
        shape = RectangleShape,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = p.frame,
            unfocusedBorderColor = p.frame,
            disabledBorderColor = p.line2,
            focusedContainerColor = p.bg2,
            unfocusedContainerColor = p.bg2,
            disabledContainerColor = p.bg2,
            focusedTextColor = p.text,
            unfocusedTextColor = p.text,
            disabledTextColor = p.faint,
            cursorColor = p.text,
            focusedPlaceholderColor = p.faint,
            unfocusedPlaceholderColor = p.faint,
            disabledPlaceholderColor = p.faint,
        ),
    )
}

@Composable
fun LedgerChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = LocalLedger.current
    Box(
        modifier
            .height(36.dp)
            .background(if (selected) p.solid else Color.Transparent)
            .border(1.dp, if (selected) p.solid else p.line2)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) p.onSolid else p.muted,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun LedgerCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalLedger.current
    val base = modifier
        .fillMaxWidth()
        .background(p.panel)
        .border(1.dp, p.frame)
    val clickableBase = if (onClick != null) base.clickable(onClick = onClick) else base
    Column(
        modifier = clickableBase.padding(padding),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
fun LedgerDivider(modifier: Modifier = Modifier, color: Color? = null, thickness: Dp = 1.dp) {
    val p = LocalLedger.current
    Box(modifier.fillMaxWidth().height(thickness).background(color ?: p.line2))
}

@Composable
fun LedgerStatusTag(
    text: String,
    color: Color? = null,
    filled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val p = LocalLedger.current
    val c = color ?: p.muted
    Box(
        modifier
            .background(if (filled) c else Color.Transparent)
            .border(1.dp, c.copy(alpha = if (filled) 1f else 0.65f))
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (filled) p.bg else c,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = LedgerMono,
            maxLines = 1,
        )
    }
}

@Composable
fun LedgerEmpty(
    title: String,
    desc: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val p = LocalLedger.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MirrorMark(size = 14.dp)
        Text(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(desc, color = p.muted, fontSize = 11.sp, lineHeight = 16.sp, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            LedgerButton(actionLabel, onAction, height = 40.dp)
        }
    }
}

// ---------- 镜面符号 ----------

@Composable
fun MirrorMark(size: Dp = 8.dp, modifier: Modifier = Modifier) {
    val p = LocalLedger.current
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRect(p.amber, topLeft = Offset.Zero, size = Size(w / 2f, h))
        drawRect(p.blockRight, topLeft = Offset(w / 2f, 0f), size = Size(w / 2f, h))
        drawRect(p.frame, topLeft = Offset.Zero, size = Size(w, h), style = Stroke(1.dp.toPx().coerceAtMost(w / 5f)))
    }
}

/** 左琥珀右墨的双面镜块，步骤 02 用；编号可空。 */
@Composable
fun MirrorBlock(
    number: String? = null,
    modifier: Modifier = Modifier,
) {
    val p = LocalLedger.current
    Row(
        modifier
            .width(26.dp)
            .height(19.dp)
            .background(p.blockRight)
            .border(1.dp, p.frame),
    ) {
        Box(
            Modifier.width(17.dp).fillMaxHeight().background(p.amber),
            contentAlignment = Alignment.Center,
        ) {
            if (number != null) {
                Text(
                    number,
                    color = Color(0xFF17150F),
                    fontFamily = LedgerMono,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 9.sp,
                )
            }
        }
        Box(
            Modifier.weight(1f).fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.width(1.dp).height(9.dp).background(p.onBlockRight))
        }
    }
}

/** 账本式进度条：琥珀底 + 墨斜纹，和图标/页面用同一套双色。 */
@Composable
fun LedgerProgress(
    fraction: Float?,
    modifier: Modifier = Modifier,
) {
    val p = LocalLedger.current
    val transition = rememberInfiniteTransition(label = "ledger-progress")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ledger-progress-phase",
    )
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val w = size.width
        val h = size.height
        val border = 1.dp.toPx()
        drawRect(p.bg2)
        val start: Float
        val end: Float
        if (fraction != null) {
            start = 0f
            end = (w * fraction.coerceIn(0f, 1f))
        } else {
            start = (((phase * 1.35f) - 0.35f) * w).coerceAtLeast(0f)
            end = (start + 0.35f * w).coerceAtMost(w)
        }
        if (end > start) {
            clipRect(left = start, top = 0f, right = end, bottom = h) {
                drawRect(p.amber, topLeft = Offset(start, 0f), size = Size(end - start, h))
                val step = 6.dp.toPx()
                val sw = 2.dp.toPx()
                var x = -h
                while (x < w + h) {
                    drawLine(p.blockRight, Offset(x, h), Offset(x + h, 0f), strokeWidth = sw)
                    x += step
                }
            }
        }
        drawRect(p.frame, topLeft = Offset.Zero, size = Size(w, h), style = Stroke(border))
    }
}

// ---------- 底部索引栏 / 子页顶栏 ----------

private val tabIndex = listOf(
    TAB_HOME to "加速",
    TAB_APPS to "应用",
    TAB_DOWNLOADS to "文件",
    TAB_FAVORITES to "收藏",
    TAB_NODES to "节点",
)

@Composable
fun LedgerIndexNav(selected: Int, onSelect: (Int) -> Unit) {
    val p = LocalLedger.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .background(p.bg)
            .drawBehind {
                drawLine(p.frame, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
            },
    ) {
        tabIndex.forEachIndexed { i, (tab, label) ->
            val isSelected = selected == tab
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (isSelected) p.solid else p.bg)
                    .clickable { onSelect(tab) },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "%02d".format(i + 1),
                        color = if (isSelected) p.accentOnSolid else p.muted,
                        fontFamily = LedgerMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        label,
                        color = if (isSelected) p.onSolid else p.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (i < tabIndex.lastIndex) {
                Box(Modifier.width(1.dp).fillMaxHeight().background(p.line2))
            }
        }
    }
}

@Composable
fun LedgerSubTopBar(
    backLabel: String,
    onBack: () -> Unit,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val p = LocalLedger.current
    Column(Modifier.fillMaxWidth().background(p.bg)) {
        LedgerMasthead()
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "← $backLabel",
                modifier = Modifier
                    .clickable(onClick = onBack)
                    .padding(vertical = 10.dp, horizontal = 0.dp),
                color = p.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            if (actionLabel != null && onAction != null) {
                LedgerLink(actionLabel, onClick = onAction)
            }
        }
        LedgerDivider(color = p.frame)
    }
}

@Composable
fun LedgerSnackbarHost(hostState: SnackbarHostState) {
    val p = LocalLedger.current
    SnackbarHost(hostState) { data ->
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                data.visuals.message,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.contrastBg)
                    .border(1.dp, p.frame)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                color = p.contrastFg,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
        }
    }
}

// ---------- 小件 ----------

/** 节点能力矩阵：raw / rel / cln / api，小方格在列表右侧复用。 */
@Composable
fun CapabilityMatrix(capabilities: List<String>, modifier: Modifier = Modifier) {
    val p = LocalLedger.current
    val canonical = listOf("raw", "release", "clone", "api")
    val ordered = canonical.filter { it in capabilities } + capabilities.filterNot { it in canonical }
    val short = mapOf("release" to "rel", "clone" to "cln")
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (ordered.isEmpty()) {
            Text("—", color = p.muted, fontSize = 9.sp, fontFamily = LedgerMono)
        } else {
            ordered.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    row.forEachIndexed { idx, cap ->
                        val filled = cap == ordered.first()
                        Box(
                            Modifier
                                .width(26.dp)
                                .height(14.dp)
                                .background(if (filled) p.solid else Color.Transparent)
                                .border(1.dp, if (filled) p.solid else p.line2),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                short[cap] ?: cap.take(3),
                                color = if (filled) p.onSolid else p.muted,
                                fontFamily = LedgerMono,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LedgerToggle(
    checked: Boolean,
    label: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalLedger.current
    Row(
        modifier
            .height(36.dp)
            .border(1.dp, p.frame)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(12.dp)
                .background(if (checked) p.amber else Color.Transparent)
                .border(1.dp, p.frame),
        )
        Spacer(Modifier.width(6.dp))
        Text("$label ${if (checked) "开" else "关"}", color = p.text, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

/** 小方章：fork / 归档 / 私有 / 最新。 */
@Composable
fun SquareTag(text: String, color: Color? = null, filled: Boolean = false) {
    val p = LocalLedger.current
    val c = color ?: p.muted
    Box(
        Modifier
            .background(if (filled) c else Color.Transparent)
            .border(1.dp, c)
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        val textColor = when {
            !filled -> c
            c == p.amber -> Color(0xFF17150F)
            else -> p.bg
        }
        Text(
            text,
            color = textColor,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
fun LedgerStatPair(label: String, value: String, modifier: Modifier = Modifier) {
    val p = LocalLedger.current
    Column(modifier.padding(vertical = 8.dp, horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = p.muted, fontSize = 9.sp)
        Text(value, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}