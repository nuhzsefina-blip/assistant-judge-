package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CourtTextAlignment
import com.example.ui.theme.NotoSansEthiopicFontFamily
import com.example.util.JudicialDocumentLayoutHelper

/**
 * Renders an Amharic judicial document with faithful line-by-line alignment
 * (Middle/Center headings, Right/Left headers & signatures, Justify/Left body)
 * and distinct Bold vs Regular Noto Sans Ethiopic typography.
 */
@Composable
fun StyledJudicialDocumentView(
    text: String,
    fontSizeSp: Float = 14.5f,
    overrideAlignment: CourtTextAlignment? = null,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    headingColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val styledLines = remember(text, overrideAlignment) {
        JudicialDocumentLayoutHelper.parseStyledLines(text, overrideAlignment)
    }

    SelectionContainer(modifier = modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            styledLines.forEach { line ->
                if (line.text.isBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                } else {
                    val resolvedSize = if (line.isSectionHeading) fontSizeSp + 2f else fontSizeSp
                    val resolvedLineHeight = resolvedSize * 1.6f
                    val resolvedColor = if (line.isSectionHeading) headingColor else textColor
                    val topPad = if (line.isSectionHeading) 6.dp else 0.dp
                    val bottomPad = if (line.isSectionHeading) 4.dp else 0.dp

                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = NotoSansEthiopicFontFamily,
                            fontSize = resolvedSize.sp,
                            lineHeight = resolvedLineHeight.sp,
                            fontWeight = if (line.isBold) FontWeight.Bold else FontWeight.Normal,
                            letterSpacing = if (line.isSectionHeading) 0.8.sp else 0.15.sp
                        ),
                        textAlign = line.alignment.composeAlign,
                        color = resolvedColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = topPad, bottom = bottomPad)
                    )
                }
            }
        }
    }
}
