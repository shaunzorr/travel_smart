package dev.waypoint.feature.flights.passport

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.designsystem.component.EmptyState
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.passport.Passport
import dev.waypoint.core.domain.passport.PassportStamp
import kotlin.math.abs

/** Stamps on one passport page (a 2 × 2 grid). */
private const val STAMPS_PER_PAGE = 4

private val PAPER = Color(0xFFF4ECD9)
private val PAPER_LINE = Color(0xFFE6DAC0)
private val PAPER_TEXT = Color(0xFF8A7B5E)
private val COVER = Color(0xFF1C2E4A)
private val GOLD = Color(0xFFD9B76A)

@Composable
internal fun PassportRoute(onBack: () -> Unit, vm: PassportViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    PassportScreen(state, onBack, vm::selectYear)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PassportScreen(state: PassportUiState, onBack: () -> Unit, onSelectYear: (Int?) -> Unit, initialPage: Int = 0) {
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Passport") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (!state.loading && state.years.isEmpty()) {
                EmptyState(
                    Icons.Rounded.Public,
                    "No stamps yet",
                    "Your passport gets a stamp each time you fly into another country. Log or complete an international flight to get the first one.",
                )
                return@Column
            }
            YearChips(state, onSelectYear)
            val stamps = state.passport.stamps
            val pageCount = 1 + (stamps.size + STAMPS_PER_PAGE - 1) / STAMPS_PER_PAGE
            val pager = rememberPagerState(initialPage = initialPage.coerceAtMost(pageCount - 1)) { pageCount }
            // A newly chosen range starts again at the cover (not on first show or rotation).
            var shownYear by rememberSaveable { mutableStateOf(state.year) }
            LaunchedEffect(state.year) {
                if (state.year != shownYear) { shownYear = state.year; pager.scrollToPage(0) }
            }
            HorizontalPager(
                state = pager,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.xl),
                pageSpacing = Spacing.md,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) { page ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (page == 0) Cover(state.passport, state.year)
                    else StampPage(stamps.drop((page - 1) * STAMPS_PER_PAGE).take(STAMPS_PER_PAGE), page)
                }
            }
            PageDots(pager, pageCount)
        }
    }
}

@Composable
private fun YearChips(state: PassportUiState, onSelect: (Int?) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        FilterChip(selected = state.year == null, onClick = { onSelect(null) }, label = { Text("All time") })
        state.years.forEach { y -> FilterChip(selected = state.year == y, onClick = { onSelect(y) }, label = { Text("$y") }) }
    }
}

/** The passport's front cover, with the totals for the selected range. */
@Composable
private fun Cover(p: Passport, year: Int?) {
    Column(
        Modifier.fillMaxWidth().aspectRatio(0.71f).clip(RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp, topStart = 6.dp, bottomStart = 6.dp))
            .background(COVER).padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Text("TRAVEL PASSPORT", color = GOLD, fontSize = 20.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Icon(Icons.Rounded.Public, contentDescription = null, tint = GOLD, modifier = Modifier.size(96.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("WAYPOINT", color = GOLD, fontSize = 16.sp, letterSpacing = 6.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(Spacing.md))
            Text(
                "${p.countries} ${if (p.countries == 1) "country" else "countries"} · ${p.stamps.size} ${if (p.stamps.size == 1) "stamp" else "stamps"}",
                color = GOLD.copy(alpha = 0.85f), fontSize = 13.sp,
            )
            Text(year?.toString() ?: "All time", color = GOLD.copy(alpha = 0.6f), fontSize = 12.sp)
            if (p.stamps.isNotEmpty()) Text("Swipe to open  ›", color = GOLD.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.padding(top = Spacing.md))
        }
    }
}

/** One paper page: faint guide lines, a header, up to four stamps placed slightly off-grid, a page number. */
@Composable
private fun StampPage(stamps: List<PassportStamp>, page: Int) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().aspectRatio(0.71f).clip(RoundedCornerShape(10.dp)).background(PAPER)
            .border(BorderStroke(1.dp, PAPER_LINE), RoundedCornerShape(10.dp)),
    ) {
        val stampSize = (maxWidth - Spacing.md * 2) / 2 - 6.dp
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val step = 22.dp.toPx()
            var y = step * 3
            while (y < size.height - step) { drawLine(PAPER_LINE, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1f); y += step }
        }
        Column(Modifier.fillMaxSize().padding(Spacing.md)) {
            Text("ENTRIES · VISAS", color = PAPER_TEXT, fontSize = 10.sp, letterSpacing = 3.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.align(Alignment.CenterHorizontally))
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.SpaceEvenly) {
                stamps.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { s ->
                            // Small, stable offsets so the page looks hand-stamped rather than tiled.
                            val h = abs((s.flightId * 31 + s.countryCode.hashCode()).toInt())
                            Stamp(s, Modifier.offset(x = ((h % 13) - 6).dp, y = (((h / 13) % 13) - 6).dp), size = stampSize)
                        }
                        if (row.size == 1) Spacer(Modifier.size(stampSize))
                    }
                }
            }
            Text("$page", color = PAPER_TEXT, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun PageDots(pager: PagerState, count: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = Spacing.md), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (count > 12) {
            Text("${pager.currentPage + 1} / $count", style = MaterialTheme.typography.labelMedium, color = WaypointTheme.colors.textSecondary)
        } else {
            repeat(count) { i ->
                Box(
                    Modifier.padding(horizontal = 3.dp).size(if (i == pager.currentPage) 8.dp else 6.dp).clip(CircleShape)
                        .background(if (i == pager.currentPage) WaypointTheme.colors.textPrimary else WaypointTheme.colors.outline),
                )
            }
        }
    }
}
