package app.zemon.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import eu.kanade.tachiyomi.animesource.model.SAnime

/** Frosted-glass look: translucent gradient fill and a soft light border (no real backdrop blur). */
@Composable
fun Modifier.glass(shape: Shape, strength: Float = 1f, base: Color? = null): Modifier {
    val tint = MaterialTheme.colorScheme.onSurface
    val under = base ?: Color.Transparent
    return this
        .clip(shape)
        .background(under)
        .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.16f * strength), tint.copy(alpha = 0.06f * strength))))
        .border(1.dp, Brush.verticalGradient(listOf(tint.copy(alpha = 0.30f), tint.copy(alpha = 0.08f))), shape)
}

// ---------------------------------------------------------------- bottom bar

@Composable
fun GlassNavBar(tab: Int, updates: Int, onTab: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    val bar = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
    Row(
        Modifier
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .fillMaxWidth()
            .glass(shape, base = bar)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        NavItem(Icons.Default.Home, "Home", tab == 0, 0) { onTab(0) }
        NavItem(Icons.Default.Explore, "Discover", tab == 1, 0) { onTab(1) }
        NavItem(Icons.Default.VideoLibrary, "Library", tab == 2, 0) { onTab(2) }
        NavItem(Icons.Default.Extension, "Extensions", tab == 3, updates) { onTab(3) }
        NavItem(Icons.Default.Settings, "Settings", tab == 4, 0) { onTab(4) }
    }
}

@Composable
private fun NavItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean, badge: Int, onClick: () -> Unit) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.focusRing(RoundedCornerShape(14.dp)).clickable(interactionSource = MutableInteractionSource(), indication = null, onClick = onClick).padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.material3.BadgedBox(badge = {
            if (badge > 0) androidx.compose.material3.Badge { androidx.compose.material3.Text("$badge") }
        }) { Icon(icon, null, tint = color, modifier = Modifier.size(26.dp)) }
        Text(label, color = color, fontSize = 11.sp, maxLines = 1, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        Box(
            Modifier.padding(top = 3.dp).size(4.dp).clip(CircleShape)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
        )
    }
}

// ---------------------------------------------------------------- header

@Composable
fun BrandTitle() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.LocalFlorist, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
        Text(
            "ZEMON", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold,
            fontSize = 22.sp, letterSpacing = 1.5.sp,
        )
    }
}

// ---------------------------------------------------------------- hero carousel

class HeroItem(val sourceId: Long, val sourceName: String, val anime: SAnime, val kicker: String)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HeroCarousel(
    items: List<HeroItem>,
    headersOf: (Long) -> NetworkHeaders?,
    inList: (HeroItem) -> Boolean,
    onOpen: (HeroItem) -> Unit,
    onList: (HeroItem) -> Unit,
) {
    if (items.isEmpty()) return
    val state = rememberPagerState(pageCount = { items.size })
    HorizontalPager(
        state = state,
        contentPadding = PaddingValues(horizontal = if (isWide()) 120.dp else 30.dp),
        pageSpacing = 12.dp,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    ) { page ->
        val item = items[page]
        val off = ((state.currentPage - page) + state.currentPageOffsetFraction).let { kotlin.math.abs(it) }.coerceIn(0f, 1f)
        val ctx = LocalContext.current
        val shape = RoundedCornerShape(26.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (isWide()) 380.dp else 300.dp)
                .graphicsLayer { val s = lerp(1f, 0.92f, off); scaleX = s; scaleY = s; alpha = lerp(1f, 0.7f, off) }
                .clip(shape)
                .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f), shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .focusRing(shape)
                .clickable { onOpen(item) },
        ) {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(item.anime.thumbnail_url)
                    .apply { headersOf(item.sourceId)?.let { httpHeaders(it) } }.build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)), startY = 250f)),
            )
            // glass info panel
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(10.dp)
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(20.dp), strength = 1.1f, base = Color(0x88000000))
                    .padding(14.dp),
            ) {
                Text(Tr.t(LocalLang.current, item.kicker).uppercase(), color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    item.anime.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = 22.sp, fontWeight = FontWeight.Bold,
                )
                val genres = item.anime.genre?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(2)?.joinToString(", ")
                Text(
                    listOfNotNull(item.sourceName, genres).joinToString("  ·  "),
                    color = Color(0xCCFFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable { onOpen(item) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.PlayArrow, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                        Text("Watch now", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))
                    }
                    val added = inList(item)
                    Row(
                        Modifier
                            .glass(RoundedCornerShape(14.dp), base = Color(0x33000000))
                            .clickable { onList(item) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (added) Icons.Default.Check else Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("List", color = Color.White, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- chips

@Composable
fun GlassChips(options: List<String>, selected: Int, onSelect: (Int) -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(options.size) { i ->
                val sel = i == selected
                val shape = RoundedCornerShape(50)
                Box(contentAlignment = Alignment.TopEnd) {
                    Text(
                        options[i], maxLines = 1,
                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = (if (sel) Modifier.clip(shape).background(MaterialTheme.colorScheme.primary) else Modifier.glass(shape, 0.8f))
                            .focusRing(shape)
                            .clickable { onSelect(i) }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                    if (sel) Icon(
                        Icons.Default.LocalFlorist, null, tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.offset(x = 5.dp, y = (-5).dp).size(14.dp),
                    )
                }
            }
        }
        trailing()
    }
}

// ---------------------------------------------------------------- poster

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassPosterCard(
    title: String,
    subtitle: String?,
    thumb: String?,
    headers: NetworkHeaders?,
    progress: Float? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val ctx = LocalContext.current
    val plang = LocalLang.current
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.focusRing(RoundedCornerShape(20.dp)).combinedClickable(interactionSource = MutableInteractionSource(), indication = null, onLongClick = onLongClick ?: { copyText(ctx, title, plang) }, onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f), shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(thumb).apply { headers?.let { httpHeaders(it) } }.build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                )
            }
        }
        Text(
            title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}


// ---------------------------------------------------------------- TV / tablet helpers

/** True on tablets, foldables, TVs and landscape phones. */
@Composable
fun isWide(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 720

/** Minimum poster width for grids. */
@Composable
fun posterMin(): androidx.compose.ui.unit.Dp = if (isWide()) 150.dp else 110.dp

/** Visible focus ring for D-pad / remote navigation. Put it before the clickable in the chain. */
@Composable
fun Modifier.focusRing(shape: Shape): Modifier {
    var focused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val ring = MaterialTheme.colorScheme.primary
    return this
        .onFocusChanged { focused = it.hasFocus || it.isFocused }
        .then(if (focused) Modifier.border(3.dp, ring, shape) else Modifier)
}

@Composable
fun GlassNavRail(tab: Int, updates: Int, onTab: (Int) -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier
            .fillMaxHeight()
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
            .glass(shape, base = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f))
            .padding(horizontal = 6.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NavItem(Icons.Default.Home, "Home", tab == 0, 0) { onTab(0) }
        NavItem(Icons.Default.Explore, "Discover", tab == 1, 0) { onTab(1) }
        NavItem(Icons.Default.VideoLibrary, "Library", tab == 2, 0) { onTab(2) }
        NavItem(Icons.Default.Extension, "Extensions", tab == 3, updates) { onTab(3) }
        NavItem(Icons.Default.Settings, "Settings", tab == 4, 0) { onTab(4) }
    }
}
