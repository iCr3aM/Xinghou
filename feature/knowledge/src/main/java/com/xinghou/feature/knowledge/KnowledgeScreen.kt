package com.xinghou.feature.knowledge

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xinghou.core.designsystem.component.GlassCard
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.domain.repository.KnowledgeRepository

@Composable
fun KnowledgeRoute(
    knowledgeRepository: KnowledgeRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries by knowledgeRepository.observeEntries()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(XinghouTokens.ContentTop, XinghouTokens.ContentBottom),
                ),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "‹ 返回",
                color = XinghouTokens.TextSecondary,
                fontSize = 16.sp,
                modifier = Modifier.clickable(onClick = onBack),
            )
            Text(
                text = "星候知识",
                color = XinghouTokens.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.padding(horizontal = 22.dp))
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(entries, key = { it.id }) { entry ->
                GlassCard(contentPadding = PaddingValues(18.dp)) {
                    Text(
                        text = entry.subtitle,
                        color = XinghouTokens.TextSecondary,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = entry.title,
                        color = XinghouTokens.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = entry.body,
                        color = XinghouTokens.TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                    )
                }
            }
        }
    }
}