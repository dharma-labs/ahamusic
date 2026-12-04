/*
 * The year, as a deck of cards you swipe through and take with you.
 *
 * Everything here is read off the two files the device already keeps: the plays history and the
 * stretches of listening the player closes when a song pauses. No request is made for it, so the
 * recap answers on a plane, and nothing that could be called a listening profile exists anywhere
 * but in this app's own storage. Clearing the history empties it, because it is the same data.
 *
 * This page draws none of the cards itself. Each one is a bitmap off the same painter the PNG and the
 * clip come out of, so what is swiped is exactly what leaves the phone.
 */
package `in`.melo.presentation.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import `in`.melo.MeloModel
import `in`.melo.R
import `in`.melo.data.RecapPeriod
import `in`.melo.data.RecapStats
import `in`.melo.presentation.components.MeloButton
import `in`.melo.presentation.components.MeloButtonSize
import `in`.melo.presentation.components.MeloButtonStyle
import `in`.melo.presentation.components.MeloIconButton
import `in`.melo.presentation.components.MeloPageScaffold
import `in`.melo.presentation.components.RecapCardPainter
import `in`.melo.presentation.components.RecapDeck
import `in`.melo.presentation.components.buildClearRecapPainter
import `in`.melo.presentation.components.buildRecapDeck
import `in`.melo.presentation.components.meloPageBarColors
import `in`.melo.presentation.components.recapPreview
import `in`.melo.presentation.components.sendRecapImage
import `in`.melo.presentation.components.sendRecapVideo
import `in`.melo.presentation.icons.MeloIcons
import `in`.melo.ui.glass.MeloAlertDialog
import `in`.melo.ui.theme.ArtworkPalette
import `in`.melo.ui.theme.DotMatrixFamily
import `in`.melo.ui.theme.MeloLayout
import `in`.melo.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Periods = listOf(RecapPeriod.Month, RecapPeriod.Year, RecapPeriod.All)

/** The deck: one finding per card, in the colours of the sleeve you played most. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AhamRecapScreen(model: MeloModel, navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var period by remember { mutableStateOf(RecapPeriod.Year) }
    var stats by remember { mutableStateOf<RecapStats?>(null) }
    var deck by remember { mutableStateOf<RecapDeck?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var chooser by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(period) {
        stats = try {
            model.recap(period)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            RecapStats(minutes = 0L, plays = 0, artists = 0, persona = null, busiestHour = null, topArtists = emptyList(), topTracks = emptyList())
        }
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

    // One build for the whole deck, off the main thread: its sleeves fetched together, its ground
    // decoded once, every card drawn before the page that shows it is reached.
    LaunchedEffect(period, shown, palette) {
        deck = null
        val current = shown ?: return@LaunchedEffect
        deck = runCatching { buildRecapDeck(context, current, period, periodLabel, palette) }.getOrNull()
    }

    /**
     * One card, then handed on: [video] for the clip rather than the picture, [save] for the gallery
     * rather than the share sheet, [clear] for the numbers with nothing behind them.
     */
    fun take(page: Int, video: Boolean, save: Boolean, clear: Boolean = false) {
        val cards = deck ?: return
        val painted = cards.painters.getOrNull(page) ?: return
        val data = cards.cards.getOrNull(page) ?: return
        if (busy != null) return
        chooser = null
        busy = context.getString(if (video) R.string.recap_making_video else R.string.recap_making_card)
        scope.launch {
            // A clip has no alpha channel for a transparent card to sit in, so the moving one always
            // wears a ground; which picture is under it was settled once, when the deck was made.
            val made = if (clear && !video) runCatching { buildClearRecapPainter(context, data) }.getOrNull() else painted
            val handed = made != null && runCatching {
                if (video) sendRecapVideo(context, made, periodLabel, save)
                else sendRecapImage(context, made, periodLabel, save)
            }.getOrDefault(false)
            if (!handed) failed = true
            busy = null
        }
    }

    MeloPageScaffold(
        topBar = {
            TopAppBar(
                colors = meloPageBarColors(),
                title = {
                    Text(
                        stringResource(R.string.recap_title),
                        fontFamily = DotMatrixFamily,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                },
                navigationIcon = {
                    MeloIconButton(
                        icon = MeloIcons.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                        onClick = { navController.popBackStack() },
                        modifier = Modifier.padding(start = MeloLayout.Space2),
                    )
                },
            )
        },
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .background(palette.background)
                .navigationBarsPadding()
                .padding(horizontal = MeloLayout.PageGutter),
        ) {
            RecapPeriodTabs(period, palette) { period = it }
            Spacer(Modifier.height(MeloLayout.Space3))

            val current = shown
            when {
                read == null || (current != null && deck == null) -> Box(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) { ContainedLoadingIndicator() }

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
                    val painters = checkNotNull(deck).painters
                    val pager = rememberPagerState(pageCount = { painters.size })
                    HorizontalPager(
                        state = pager,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = MeloLayout.Space6),
                        pageSpacing = MeloLayout.Space3,
                        verticalAlignment = Alignment.Top,
                    ) { page ->
                        RecapCardPage(
                            painter = painters[page],
                            palette = palette,
                            busy = busy != null,
                            onSave = { take(page, video = false, save = true) },
                            onClip = { take(page, video = true, save = true) },
                            onClear = { take(page, video = false, save = true, clear = true) },
                            onShare = { chooser = page },
                        )
                    }
                    if (painters.size > 1) RecapDots(pager.currentPage, painters.size, palette)
                }
            }
        }
    }

    if (failed) MeloAlertDialog(
        onDismissRequest = { failed = false },
        title = { Text(stringResource(R.string.recap_title)) },
        text = { Text(stringResource(R.string.recap_share_failed)) },
        confirmButton = {
            MeloButton(
                text = stringResource(android.R.string.ok),
                onClick = { failed = false },
                size = MeloButtonSize.Medium,
                style = MeloButtonStyle.Text,
            )
        },
    )

    val working = busy
    if (working != null) MeloAlertDialog(
        onDismissRequest = { },
        title = { Text(stringResource(R.string.recap_title)) },
        text = { Text(working) },
        confirmButton = { },
    )

    val page = chooser
    if (page != null) MeloAlertDialog(
        onDismissRequest = { chooser = null },
        title = { Text(stringResource(R.string.recap_share_title)) },
        text = {
            Column {
                RecapChoice(R.string.recap_send_photo) { take(page, video = false, save = false) }
                RecapChoice(R.string.recap_send_photo_clear) { take(page, video = false, save = false, clear = true) }
                RecapChoice(R.string.recap_send_video) { take(page, video = true, save = false) }
                RecapChoice(R.string.recap_save_photo_clear) { take(page, video = false, save = true, clear = true) }
                RecapChoice(R.string.recap_save_video) { take(page, video = true, save = true) }
            }
        },
        confirmButton = {
            MeloButton(
                text = stringResource(android.R.string.cancel),
                onClick = { chooser = null },
                size = MeloButtonSize.Medium,
                style = MeloButtonStyle.Text,
            )
        },
    )
}

/**
 * The window a recap is read over, as three words rather than three boxes.
 *
 * A segmented control costs a card its width on a phone. A lit word with a mark under it says the
 * same thing in a fraction of the space and leaves the deck the whole screen.
 */
@Composable
private fun RecapPeriodTabs(selected: RecapPeriod, palette: ArtworkPalette, onSelect: (RecapPeriod) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MeloLayout.Space6, Alignment.CenterHorizontally),
    ) {
        Periods.forEach { period ->
            val at = period == selected
            val label = stringResource(
                when (period) {
                    RecapPeriod.Month -> R.string.recap_period_month
                    RecapPeriod.Year -> R.string.recap_period_year
                    RecapPeriod.All -> R.string.recap_period_all
                },
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable(enabled = !at) { onSelect(period) }
                    .padding(top = MeloLayout.Space3, bottom = MeloLayout.Space2),
            ) {
                Text(
                    label,
                    fontSize = 15.sp,
                    fontWeight = if (at) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (at) palette.onBackground else palette.onBackgroundVariant,
                    modifier = Modifier.alpha(if (at) 1f else 0.72f),
                )
                Spacer(Modifier.height(7.dp))
                Box(
                    Modifier
                        .width(if (at) 20.dp else 5.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (at) palette.accent else palette.divider),
                )
            }
        }
    }
}

/** One card of the deck, and the ways to take it away. */
@Composable
private fun RecapCardPage(
    painter: RecapCardPainter,
    palette: ArtworkPalette,
    busy: Boolean,
    onSave: () -> Unit,
    onClip: () -> Unit,
    onClear: () -> Unit,
    onShare: () -> Unit,
) {
    // Drawn off the main thread, and only while this page is composed: a deck is nine canvases, and
    // the one being read is the only one worth the pixels.
    var card by remember(painter) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(painter) {
        card = withContext(Dispatchers.Default) { runCatching { recapPreview(painter) }.getOrNull() }
    }
    val arrived = card
    val appear by animateFloatAsState(if (arrived == null) 0f else 1f, tween(260), label = "recapCard")

    // The card is sized from what the actions leave, not from the page width. A 9:16 box driven by
    // width alone needs 555dp of height on a 360dp phone, which is more than the pager has once the
    // bar, the tabs and the dots are paid for, so the row underneath it fell outside the viewport and
    // got clipped: the buttons existed and nobody could reach them.
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(MeloLayout.Space4))
                    .background(palette.divider),
                contentAlignment = Alignment.Center,
            ) {
                if (arrived != null) Image(
                    bitmap = arrived.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().alpha(appear),
                )
            }
        }
        Spacer(Modifier.height(MeloLayout.Space4))
        // Four ways to take a card, all of them named. Two download arrows side by side read as one
        // button twice, and a transparent card nobody can see coming is a card nobody takes.
        Row(
            horizontalArrangement = Arrangement.spacedBy(MeloLayout.Space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MeloButton(
                text = stringResource(R.string.recap_save_this),
                onClick = onSave,
                icon = MeloIcons.Download,
                enabled = !busy,
                size = MeloButtonSize.Medium,
                style = MeloButtonStyle.Primary,
                modifier = Modifier.weight(1f),
            )
            MeloButton(
                text = stringResource(R.string.recap_share),
                onClick = onShare,
                icon = MeloIcons.Share,
                enabled = !busy,
                size = MeloButtonSize.Medium,
                style = MeloButtonStyle.Tonal,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.padding(top = MeloLayout.Space2),
            horizontalArrangement = Arrangement.spacedBy(MeloLayout.Space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Both words, not an arrow and a guess: the clip and the bare card are the two takes people
            // ask for, and neither survived being buried in a dialog behind a download glyph.
            MeloButton(
                text = stringResource(R.string.recap_clip_this),
                onClick = onClip,
                icon = MeloIcons.Video,
                enabled = !busy,
                size = MeloButtonSize.Medium,
                style = MeloButtonStyle.Text,
                modifier = Modifier.weight(1f),
            )
            MeloButton(
                text = stringResource(R.string.recap_clear_this),
                onClick = onClear,
                icon = MeloIcons.Image,
                enabled = !busy,
                size = MeloButtonSize.Medium,
                style = MeloButtonStyle.Text,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun RecapDots(page: Int, count: Int, palette: ArtworkPalette) {
    Row(
        Modifier.fillMaxWidth().padding(top = MeloLayout.Space3, bottom = MeloLayout.Space2),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val at = page == index
            Box(
                Modifier
                    .height(6.dp)
                    .width(if (at) 20.dp else 6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (at) palette.accent else palette.divider),
            )
        }
    }
}

/** One way to let a card go: to an app, or to the device's own gallery. */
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
