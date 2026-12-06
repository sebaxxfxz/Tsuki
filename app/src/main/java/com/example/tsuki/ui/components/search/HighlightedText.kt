package com.example.tsuki.ui.components.search

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.example.tsuki.search.SearchQueryPolicy
import java.text.Normalizer
import java.util.Locale

internal fun findHighlightRanges(text: String, query: String): List<IntRange> {
    val normalizedQuery = SearchQueryPolicy.normalize(query)
    if (normalizedQuery.length < SearchQueryPolicy.MIN_QUERY_LENGTH || text.isEmpty()) {
        return emptyList()
    }
    val foldedQuery = SearchQueryPolicy.foldForMatch(normalizedQuery)
    if (foldedQuery.isEmpty()) return emptyList()

    val foldedBuilder = StringBuilder(text.length)
    val indexMap = IntArray(text.length * 2)
    var mapSize = 0

    for (origIndex in text.indices) {
        val decomposed = Normalizer.normalize(text[origIndex].toString(), Normalizer.Form.NFD)
        for (ch in decomposed) {
            if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) continue
            val lower = ch.lowercaseChar()
            if (mapSize >= indexMap.size) break
            foldedBuilder.append(lower)
            indexMap[mapSize] = origIndex
            mapSize += 1
        }
    }

    val foldedText = foldedBuilder.toString()
    if (foldedText.length < foldedQuery.length) return emptyList()

    val ranges = mutableListOf<IntRange>()
    var searchFrom = 0
    while (searchFrom <= foldedText.length - foldedQuery.length) {
        val found = foldedText.indexOf(foldedQuery, startIndex = searchFrom)
        if (found < 0) break
        val endFolded = found + foldedQuery.length - 1
        val origStart = indexMap[found]
        val origEnd = indexMap[endFolded]
        ranges.add(origStart..origEnd)
        searchFrom = found + foldedQuery.length
    }
    return ranges
}

@Composable
fun HighlightedText(
    text: String,
    query: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val highlightColor = MaterialTheme.colorScheme.primary
    val annotated = remember(text, query, highlightColor) {
        val ranges = findHighlightRanges(text, query)
        buildAnnotatedString {
            append(text)
            for (range in ranges) {
                val endExclusive = (range.last + 1).coerceAtMost(text.length)
                if (range.first in 0 until endExclusive) {
                    addStyle(
                        style = SpanStyle(
                            color = highlightColor,
                            fontWeight = FontWeight.SemiBold
                        ),
                        start = range.first,
                        end = endExclusive
                    )
                }
            }
        }
    }
    Text(
        text = annotated,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow
    )
}
