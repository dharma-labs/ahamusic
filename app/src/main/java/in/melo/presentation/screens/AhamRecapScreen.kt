/*
 * The year, as five cards you swipe through.
 *
 * Everything here is read off the two files the device already keeps: the plays history and the
 * stretches of listening the player closes when a song pauses. No request is made for it, so the
 * recap answers on a plane, and nothing that could be called a listening profile exists anywhere
 * but in this app's own storage. Clearing the history empties it, because it is the same data.
 */
package `in`.melo.presentation.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import `in`.melo.R
import `in`.melo.MeloModel
import `in`.melo.data.RecapPeriod
import `in`.melo.data.RecapStats
import `in`.melo.presentation.components.AhamScenery
import `in`.melo.presentation.components.SceneryTint
import `in`.melo.presentation.components.buildRecapCard
import `in`.melo.presentation.components.RecapGround
import `in`.melo.presentation.components.recapBackdrop
import `in`.melo.presentation.components.recapLayoutFor
import `in`.melo.presentation.components.sendRecapImage
import `in`.melo.presentation.components.sendRecapVideo
import `in`.melo.presentation.components.MeloButton
import `in`.melo.presentation.components.MeloButtonSize
import `in`.melo.presentation.components.MeloButtonStyle
import `in`.melo.presentation.components.MeloIconButton
import `in`.melo.presentation.components.MeloPageScaffold
import `in`.melo.presentation.components.formatRecapCount
import `in`.melo.presentation.components.meloPageBarColors
import `in`.melo.presentation.components.recapHeroValue
import `in`.melo.presentation.components.recapPersonaBand
import `in`.melo.presentation.components.recapPx
import `in`.melo.presentation.components.recapScenery
import `in`.melo.presentation.components.recapTint
import `in`.melo.presentation.icons.MeloIcons
import `in`.melo.presentation.utils.LocalReducedMotion
import `in`.melo.ui.glass.MeloAlertDialog
import `in`.melo.ui.glass.MeloSegmentedControl
import `in`.melo.ui.theme.ArtworkPalette
import `in`.melo.ui.theme.DotMatrixFamily
import `in`.melo.ui.theme.GoogleSansRounded
import `in`.melo.ui.theme.MeloLayout
import `in`.melo.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Periods = listOf(RecapPeriod.Month, RecapPeriod.Year, RecapPeriod.All)
private const val PAGES = 5

/** The deck: one finding per card, in the colours of the sleeve you played most. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AhamRecapScreen(model: MeloModel, navController: NavHostController) {
    var period by remember { mutableStateOf(RecapPeriod.Year) }
    var stats by remember { mutableStateOf<RecapStats?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var chooser by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(period) {
        stats = try { model.recap(period) } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { RecapStats(minutes = 0L, plays = 0, artists = 0, persona = null, busiestHour = null, topArtists = emptyList(), topTracks = emptyList()) }
    }

    val read = stats
    val shown = read?.takeIf { !it.isEmpty }
    val sleeveOf = shown?.topTracks?.firstOrNull()?.artworkUrl ?: shown?.topArtists?.firstOrNull()?.artworkUrl
    val palette = rememberArtworkPalette(sleeveOf)
    val periodLabel = stringResource(
        when (period) {
            RecapPeriod.Month -> R.string.recap_period_month
            RecapPeriod.Year -> R.string.recap_period_year
            RecapPeriod.All -> R.string.recap_period_all
        },
    )
    val hero = shown?.let { recapHeroValue(it) }

    /**
     * The card, then handed on: [video] for the clip rather than the picture, [save] for the gallery
     * rather than the share sheet, [clear] for the numbers with nothing behind them.
     */
    fun take(video: Boolean, save: Boolean, clear: Boolean = false) {
        val current = shown ?: return
        val figure = hero ?: return
        if (busy != null) return
        chooser = false
        busy = context.getString(if (video) R.string.recap_making_video else R.string.recap_making_card)
        scope.launch {
            // A clip has no alpha channel for a transparent card to sit in, so the moving one always
            // wears a ground; which ground, and which picture under it, is decided by the exporter.
            val surface = if (clear && !video) RecapGround.Clear else if ((0..2).random() == 0) RecapGround.Duotone else RecapGround.Photo
            val painter = runCatching {
                buildRecapCard(
                    context, current, periodLabel, palette, figure.first, figure.second,
                    arrangement = recapLayoutFor(period), surface = surface,
                )
            }.getOrNull()
            val handed = painter != null && runCatching {
                if (video) sendRecapVideo(context, painter, periodLabel, save)
                else sendRecapImage(context, painter, periodLabel, save)
            }.getOrDefault(false)
            if (!handed) failed = true
            busy = null
        }
    }

    `in`.melo.presentation.components.MeloPageScaffold(
        topBar = {
            TopAppBar(
                colors = `in`.melo.presentation.components.meloPageBarColors(),
                title = { Text(stringResource(R.string.recap_title), fontFamily = DotMatrixFamily, modifier = Modifier.padding(start = 8.dp)) },
                navigationIcon = {
                    MeloIconButton(
                        icon = MeloIcons.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                        onClick = { navController.popBackStack() },
                        modifier = Modifier.padding(start = MeloLayout.Space2),
                    )
                },
                actions = {
                    if (shown != null) MeloIconButton(
                        icon = MeloIcons.Share,
                        contentDescription = stringResource(R.string.recap_share),
                        onClick = { chooser = true },
                        enabled = busy == null,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                },
            )
        },
    ) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).background(palette.background)
                .navigationBarsPadding().padding(horizontal = MeloLayout.PageGutter),
        ) {
            MeloSegmentedControl(
                options = Periods.map {
                    stringResource(
                        when (it) {
                            RecapPeriod.Month -> R.string.recap_period_month
                            RecapPeriod.Year -> R.string.recap_period_year
                            RecapPeriod.All -> R.string.recap_period_all
                        },
                    )
                },
                selectedIndex = Periods.indexOf(period),
                onSelect = { period = Periods[it] },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(MeloLayout.Space5))

            val current = shown
            when {
                read == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
                current == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.recap_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.onBackgroundVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = MeloLayout.Space8),
                    )
                }
                else -> {
                    val pager = rememberPagerState(pageCount = { PAGES })
                    HorizontalPager(
                        state = pager,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = MeloLayout.Space8),
                        pageSpacing = MeloLayout.Space3,
                        beyondViewportPageCount = 1,
                    ) { page ->
                        RecapStoryPage(page, current, periodLabel, palette, pager.currentPage == page)
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = MeloLayout.Space4, bottom = MeloLayout.Space3),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(PAGES) { index ->
                            val at = pager.currentPage == index
                            Box(
                                Modifier.height(6.dp).width(if (at) 20.dp else 6.dp).clip(RoundedCornerShape(3.dp))
                                    .background(if (at) palette.accent else palette.divider),
                            )
                        }
                    }
                }
            }
        }
    }

    if (failed) MeloAlertDialog(
        onDismissRequest = { failed = false },
        title = { Text(stringResource(R.string.recap_title)) },
        text = { Text(stringResource(R.string.recap_share_failed)) },
        confirmButton = { MeloButton(text = stringResource(android.R.string.ok), onClick = { failed = false }, size = MeloButtonSize.Medium, style = MeloButtonStyle.Text) },
    )

    val working = busy
    if (working != null) MeloAlertDialog(
        onDismissRequest = { },
        title = { Text(stringResource(R.string.recap_title)) },
        text = { Text(working) },
        confirmButton = { },
    )

    if (chooser) MeloAlertDialog(
        onDismissRequest = { chooser = false },
        title = { Text(stringResource(R.string.recap_share_title)) },
        text = {
            Column {
                RecapChoice(R.string.recap_send_photo) { take(video = false, save = false) }
                RecapChoice(R.string.recap_send_photo_clear) { take(video = false, save = false, clear = true) }
                RecapChoice(R.string.recap_send_video) { take(video = true, save = false) }
                RecapChoice(R.string.recap_save_photo) { take(video = false, save = true) }
                RecapChoice(R.string.recap_save_photo_clear) { take(video = false, save = true, clear = true) }
                RecapChoice(R.string.recap_save_video) { take(video = true, save = true) }
            }
        },
        confirmButton = { MeloButton(text = stringResource(android.R.string.cancel), onClick = { chooser = false }, size = MeloButtonSize.Medium, style = MeloButtonStyle.Text) },
    )
}

/** One way to let the card go: to an app, or to the device's own gallery. */
@Composable
private fun RecapChoice(label: Int, onClick: () -> Unit) {
    MeloButton(
        text = stringResource(label),
        onClick = onClick,
        size = MeloButtonSize.Medium,
        style = MeloButtonStyle.Text,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** One card of the deck. */
@Composable
private fun RecapStoryPage(
    page: Int,
    stats: RecapStats,
    periodLabel: String,
    palette: ArtworkPalette,
    active: Boolean,
) {
    val hero = recapHeroValue(stats)
    val band = stats.persona?.let { stringResource(R.string.recap_persona, recapPersonaBand(it)) }
    RecapPanel(page, palette, active) {
        when (page) {
            0 -> {
                StoryKicker(periodLabel, palette)
                Spacer(Modifier.height(MeloLayout.Space8))
                StoryFigure(hero.first, hero.second, palette, active)
                Spacer(Modifier.height(MeloLayout.Space6))
                Text(
                    stringResource(R.string.recap_plays, stats.plays) + " · " +
                        stringResource(R.string.recap_artists, stats.artists),
                    color = palette.onBackgroundVariant, fontSize = 17.sp,
                )
                if (band != null) Text(band, color = palette.accent, fontSize = 17.sp)
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.recap_swipe), color = palette.onBackgroundVariant, fontSize = 13.sp)
            }
            1 -> {
                val top = stats.topArtists.firstOrNull()
                StoryKicker(stringResource(R.string.recap_number_one), palette)
                Spacer(Modifier.weight(1f))
                if (top == null) Text(
                    stringResource(R.string.recap_empty), color = palette.onBackgroundVariant, fontSize = 17.sp,
                ) else Column(verticalArrangement = Arrangement.spacedBy(MeloLayout.Space5)) {
                    StorySleeve(top.artworkUrl, 132.dp, palette)
                    Text(
                        top.name, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold,
                        color = palette.onBackground, fontSize = 30.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.recap_started, top.plays),
                        color = palette.onBackgroundVariant, fontSize = 16.sp,
                    )
                }
                Spacer(Modifier.weight(1f))
            }
            2 -> StoryList(stringResource(R.string.recap_top_artists), stats.topArtists, palette, active)
            3 -> StoryList(stringResource(R.string.recap_top_tracks), stats.topTracks, palette, active)
            else -> {
                StoryKicker(stringResource(R.string.recap_in_short), palette)
                Spacer(Modifier.height(MeloLayout.Space6))
                StoryFigure(hero.first, hero.second, palette, active)
                Spacer(Modifier.height(MeloLayout.Space6))
                stats.topArtists.firstOrNull()?.let {
                    StoryLine(stringResource(R.string.recap_number_one), it.name, it.plays, palette)
                }
                stats.topTracks.firstOrNull()?.let {
                    StoryLine(stringResource(R.string.recap_top_tracks), it.name, it.plays, palette)
                }
                if (band != null) Text(band, color = palette.accent, fontSize = 16.sp, modifier = Modifier.padding(top = MeloLayout.Space4))
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.recap_subtitle), color = palette.onBackgroundVariant, fontSize = 13.sp)
            }
        }
    }
}

/**
 * The card a finding sits on: a scene of drawn light behind it, lifting into place when the deck
 * reaches it. The scene breathes while the page is the one being read and holds still off-screen.
 */
@Composable
private fun RecapPanel(
    page: Int,
    palette: ArtworkPalette,
    active: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MeloLayout.CardShape
    val tint = recapTint(palette)
    val reduced = LocalReducedMotion.current
    val drift = if (active && !reduced) {
        val transition = rememberInfiniteTransition(label = "recapDrift")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 6.2832f,
            animationSpec = infiniteRepeatable(tween(26000, easing = LinearEasing), RepeatMode.Restart),
            label = "recapPhase",
        ).value
    } else {
        0f
    }
    val appear = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        if (reduced) {
            appear.snapTo(1f)
        } else {
            appear.snapTo(0f)
            appear.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .padding(MeloLayout.Space2)
            .clip(shape)
            .background(palette.background),
    ) {
        RecapBackdrop(page, tint, drift)
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            palette.background.copy(alpha = 0.30f),
                            palette.background.copy(alpha = 0.56f),
                            palette.background.copy(alpha = 0.86f),
                        ),
                    ),
                ),
        )
        Box(Modifier.matchParentSize().border(1.dp, palette.divider, shape))
        Column(
            Modifier
                .fillMaxSize()
                .padding(MeloLayout.Space6)
                .graphicsLayer {
                    alpha = appear.value
                    translationY = (1f - appear.value) * 22.dp.toPx()
                    val s = 0.97f + 0.03f * appear.value
                    scaleX = s
                    scaleY = s
                },
        ) { content() }
    }
}

/**
 * What a card sits on: one of the collected backdrops, breathing a little, or — where a build has
 * them deleted, which [NOTICE] asks a fork to do — the light the app draws for itself.
 */
@Composable
private fun RecapBackdrop(page: Int, tint: SceneryTint, drift: Float) {
    val context = LocalContext.current
    val res = remember(page) { recapBackdrop(context, page) }
    if (res == 0) {
        AhamScenery(recapScenery(page), tint, seed = page * 977L, drift = drift, modifier = Modifier.fillMaxSize(), markAlpha = 0.55f)
        return
    }
    Image(
        painter = painterResource(res),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().clipToBounds().graphicsLayer {
            scaleX = 1.06f
            scaleY = 1.06f
            translationY = kotlin.math.sin(drift) * 10.dp.toPx()
        },
    )
}

/** A row of a list, lifting in a beat after the rows above it. */
@Composable
private fun recapStagger(index: Int, active: Boolean): Modifier {
    if (!active || LocalReducedMotion.current) return Modifier
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        a.snapTo(0f)
        delay(index * 70L)
        a.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
    }
    return Modifier.graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 16.dp.toPx()
    }
}

@Composable
private fun StoryKicker(text: String, palette: ArtworkPalette) {
    Text(text, fontFamily = DotMatrixFamily, color = palette.accent, fontSize = 20.sp)
}

/** The figure a card leads with, counting up to itself when the deck arrives. */
@Composable
private fun StoryFigure(value: Long, label: String, palette: ArtworkPalette, active: Boolean) {
    val reduced = LocalReducedMotion.current
    val progress = if (!active || reduced) 1f else {
        val a = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            a.snapTo(0f)
            a.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
        a.value
    }
    Column {
        Text(
            formatRecapCount((value * progress).toLong()),
            fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, color = palette.onBackground,
            fontSize = 64.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(label, color = palette.onBackgroundVariant, fontSize = 16.sp)
    }
}

@Composable
private fun StoryLine(kicker: String, value: String, plays: Int, palette: ArtworkPalette) {
    Column(Modifier.padding(top = MeloLayout.Space4)) {
        Text(kicker, color = palette.accent, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MeloLayout.Space3)) {
            Text(
                value, fontFamily = GoogleSansRounded, fontWeight = FontWeight.SemiBold, color = palette.onBackground,
                fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(stringResource(R.string.recap_started, plays), color = palette.onBackgroundVariant, fontSize = 13.sp)
        }
    }
}

@Composable
private fun StoryList(label: String, items: List<`in`.melo.data.RecapItem>, palette: ArtworkPalette, active: Boolean) {
    StoryKicker(label, palette)
    Spacer(Modifier.height(MeloLayout.Space5))
    if (items.isEmpty()) Text(stringResource(R.string.recap_empty), color = palette.onBackgroundVariant, fontSize = 16.sp)
    items.forEachIndexed { index, item ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = MeloLayout.Space3)
                .then(recapStagger(index, active)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MeloLayout.Space4),
        ) {
            Text("${index + 1}", fontFamily = DotMatrixFamily, color = palette.onBackgroundVariant, fontSize = 18.sp)
            StorySleeve(item.artworkUrl, 52.dp, palette)
            Column(Modifier.weight(1f)) {
                Text(
                    item.name, fontFamily = GoogleSansRounded, fontWeight = FontWeight.SemiBold,
                    color = palette.onBackground, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(stringResource(R.string.recap_started, item.plays), color = palette.onBackgroundVariant, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun StorySleeve(url: String?, size: androidx.compose.ui.unit.Dp, palette: ArtworkPalette) {
    val shape = RoundedCornerShape(size * 0.08f)
    Box(Modifier.size(size).clip(shape).background(palette.divider)) {
        `in`.melo.presentation.components.SmartImage(
            model = url,
            contentDescription = null,
            modifier = Modifier.size(size),
            shape = shape,
            crossfadeDurationMillis = 0,
            placeholderModel = null,
            placeHolderBackgroundColor = palette.divider,
        )
    }
}
