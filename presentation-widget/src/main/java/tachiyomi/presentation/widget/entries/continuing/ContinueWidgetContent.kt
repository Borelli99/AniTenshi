package tachiyomi.presentation.widget.entries.continuing

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import eu.kanade.tachiyomi.core.common.Constants
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.widget.R
import tachiyomi.presentation.widget.entries.continuing.ContinueWidgetLayout.Companion.COVER_TITLE_GAP
import tachiyomi.presentation.widget.entries.continuing.ContinueWidgetLayout.Companion.DIVIDER_HEIGHT
import tachiyomi.presentation.widget.entries.continuing.ContinueWidgetLayout.Companion.HEADER_HEIGHT
import tachiyomi.presentation.widget.entries.continuing.ContinueWidgetLayout.Companion.PADDING_BOTTOM
import tachiyomi.presentation.widget.entries.continuing.ContinueWidgetLayout.Companion.PADDING_HORIZONTAL
import tachiyomi.presentation.widget.entries.continuing.ContinueWidgetLayout.Companion.PADDING_TOP
import tachiyomi.presentation.widget.entries.continuing.ContinueWidgetLayout.Companion.ROW_GAP
import tachiyomi.presentation.widget.entries.continuing.ContinueWidgetLayout.Companion.SECTION_GAP
import tachiyomi.presentation.widget.util.appWidgetBackgroundRadius

/** AniTenshi: corners of the covers, as in the preview. */
internal val CoverRadius = 10.dp

/** AniTenshi: the text colours of the «Continue» widgets, light and dark as the phone (choice 7A). */
private object ContinueColors {
    private val Navy = Color(0xFF1B1446)
    private val Ivory = Color(0xFFF6F2EA)

    val title = ColorProvider(day = Navy, night = Ivory)
    val secondary = ColorProvider(day = Color(0xFF5A5480), night = Color(0xFFB9B2D9))
    val onAccent = ColorProvider(day = Ivory, night = Navy)
    val onGold = ColorProvider(day = Navy, night = Navy)
}

/** The widget's card: colour, border and corners of the phone's widgets. */
private val ContainerModifier: GlanceModifier
    get() = GlanceModifier
        .fillMaxSize()
        .background(ImageProvider(R.drawable.continue_widget_background))
        .appWidgetBackground()
        .appWidgetBackgroundRadius()

@Composable
fun ContinueWidgetContent(isAnime: Boolean, items: List<ContinueWidgetEntry>?, fontScale: Float) {
    val size = LocalSize.current
    val layout = ContinueWidgetLayout.of(size.width.value, size.height.value)
    when {
        // Still loading: only the card, as in the phone's first drawing
        items == null -> Box(modifier = ContainerModifier) {}

        items.isEmpty() -> ContinueWidgetEmpty(isAnime = isAnime, compact = layout.mode == ContinueWidgetMode.ROW)

        else -> Column(
            modifier = ContainerModifier.padding(
                start = PADDING_HORIZONTAL.dp,
                end = PADDING_HORIZONTAL.dp,
                top = PADDING_TOP.dp,
                bottom = PADDING_BOTTOM.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val first = items.first()
            when (layout.mode) {
                ContinueWidgetMode.ROW -> WideRow(isAnime, first, layout)

                ContinueWidgetMode.GRID -> {
                    Header(isAnime)
                    Spacer(GlanceModifier.height(SECTION_GAP.dp))
                    CoverGrid(isAnime, items.take(layout.columns), layout, fontScale)
                }

                ContinueWidgetMode.ROW_AND_GRID -> {
                    Header(isAnime)
                    Spacer(GlanceModifier.height(SECTION_GAP.dp))
                    WideRow(isAnime, first, layout)
                    val next = items.drop(1).take(layout.columns)
                    if (next.isNotEmpty()) {
                        Spacer(GlanceModifier.height(SECTION_GAP.dp))
                        Box(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .height(DIVIDER_HEIGHT.dp)
                                .background(ImageProvider(R.drawable.continue_widget_divider)),
                        ) {}
                        Spacer(GlanceModifier.height(SECTION_GAP.dp))
                        CoverGrid(isAnime, next, layout, fontScale)
                    }
                }
            }
        }
    }
}

/** «Continue watching ›»: opens the app. */
@Composable
private fun Header(isAnime: Boolean) {
    val context = LocalContext.current
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(HEADER_HEIGHT.dp)
            .clickable(actionStartActivity(openAppIntent(context))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(
                if (isAnime) R.drawable.continue_widget_ic_header_anime else R.drawable.continue_widget_ic_header_manga,
            ),
            contentDescription = null,
            modifier = GlanceModifier.size(18.dp),
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = context.stringResource(
                if (isAnime) TLMR.strings.anitenshi_continue_watching else TLMR.strings.anitenshi_continue_reading,
            ),
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = ContinueColors.title, fontSize = 14.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        Image(
            provider = ImageProvider(R.drawable.continue_widget_ic_chevron),
            contentDescription = null,
            modifier = GlanceModifier.size(18.dp),
        )
    }
}

/** The first title, wide: cover, name, «Episode 5 · 12 min left», the bar and the play button. */
@Composable
private fun WideRow(isAnime: Boolean, entry: ContinueWidgetEntry, layout: ContinueWidgetLayout) {
    val context = LocalContext.current
    val item = entry.item
    val action = actionStartActivity(continueIntent(context, isAnime, item.id))
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .clickable(action)
            .semantics { contentDescription = context.continueDescription(isAnime, item) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(
            cover = entry.cover,
            width = layout.rowCoverWidth,
            height = layout.rowCoverHeight,
            progressPercent = item.progressPercent,
        )
        Spacer(GlanceModifier.width(ROW_GAP.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = item.title,
                style = TextStyle(color = ContinueColors.title, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(5.dp))
            Text(
                text = context.rowDetail(isAnime, item),
                style = TextStyle(color = ContinueColors.secondary, fontSize = 12.5.sp),
                maxLines = 1,
            )
            item.progressPercent?.takeIf { layout.showRowBar }?.let { percent ->
                Spacer(GlanceModifier.height(8.dp))
                ProgressBar(width = layout.rowTextWidth, percent = percent)
            }
        }
        if (layout.showPlayButton) {
            Spacer(GlanceModifier.width(ROW_GAP.dp))
            Box(
                modifier = GlanceModifier
                    .size(layout.playButtonSize.dp)
                    .background(ImageProvider(R.drawable.continue_widget_play))
                    .cornerRadius((layout.playButtonSize / 2).dp)
                    .clickable(action),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.continue_widget_ic_play),
                    contentDescription = null,
                    modifier = GlanceModifier.size((layout.playButtonSize * PLAY_ICON_RATIO).dp),
                )
            }
        }
    }
}

/** The play icon is 22 dp in the 48 dp button of the preview. */
private const val PLAY_ICON_RATIO = 22f / 48f

@Composable
private fun ProgressBar(width: Float, percent: Int) {
    Box(
        modifier = GlanceModifier
            .width(width.dp)
            .height(4.dp)
            .background(ImageProvider(R.drawable.continue_widget_track)),
    ) {
        Box(
            modifier = GlanceModifier
                .width((width * percent / 100f).dp)
                .height(4.dp)
                .background(ImageProvider(R.drawable.continue_widget_bar)),
        ) {}
    }
}

/** The next titles as covers, as in the Home: gold pill with the number, gold line, name below. */
@Composable
private fun CoverGrid(
    isAnime: Boolean,
    entries: List<ContinueWidgetEntry>,
    layout: ContinueWidgetLayout,
    fontScale: Float,
) {
    val context = LocalContext.current
    // Columns of the same width, each cover in the middle of its own: at least COVER_GAP between two covers
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        repeat(layout.columns) { index ->
            val entry = entries.getOrNull(index)
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .let { modifier ->
                        if (entry == null) {
                            modifier
                        } else {
                            modifier
                                .clickable(actionStartActivity(continueIntent(context, isAnime, entry.item.id)))
                                .semantics { contentDescription = context.continueDescription(isAnime, entry.item) }
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (entry != null) {
                    Cover(
                        cover = entry.cover,
                        width = layout.coverWidth,
                        height = layout.coverHeight,
                        progressPercent = entry.item.progressPercent,
                        pill = entry.item.number?.let { number ->
                            ContinuePill.fit(
                                label = context.stringResource(
                                    if (isAnime) {
                                        TLMR.strings.anitenshi_episode_short
                                    } else {
                                        TLMR.strings.anitenshi_chapter_short
                                    },
                                    number,
                                ),
                                number = number,
                                coverWidth = layout.coverWidth,
                                fontScale = fontScale,
                            )
                        },
                        isAnime = isAnime,
                    )
                    Spacer(GlanceModifier.height(COVER_TITLE_GAP.dp))
                    Text(
                        text = entry.item.title,
                        modifier = GlanceModifier.width(layout.coverWidth.dp),
                        style = TextStyle(
                            color = ContinueColors.title,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun Cover(
    cover: Bitmap?,
    width: Float,
    height: Float,
    progressPercent: Int?,
    pill: ContinuePill? = null,
    isAnime: Boolean = true,
) {
    Box(
        modifier = GlanceModifier
            .size(width.dp, height.dp)
            .cornerRadius(CoverRadius),
        contentAlignment = Alignment.BottomEnd,
    ) {
        Image(
            provider = cover?.let { ImageProvider(it) } ?: ImageProvider(R.drawable.continue_widget_cover_placeholder),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize().cornerRadius(CoverRadius),
            contentScale = ContentScale.Crop,
        )
        if (progressPercent != null) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(ImageProvider(R.drawable.continue_widget_cover_line_track)),
            ) {
                Box(
                    modifier = GlanceModifier
                        .width((width * progressPercent / 100f).dp)
                        .height(3.dp)
                        .background(ImageProvider(R.drawable.continue_widget_cover_line)),
                ) {}
            }
        }
        if (pill != null) {
            Box(
                modifier = GlanceModifier.padding(
                    end = ContinuePill.MARGIN_END.dp,
                    bottom = ContinuePill.MARGIN_BOTTOM.dp,
                ),
            ) {
                Row(
                    modifier = GlanceModifier
                        .height(ContinuePill.HEIGHT.dp)
                        .background(ImageProvider(R.drawable.continue_widget_pill))
                        .cornerRadius((ContinuePill.HEIGHT / 2).dp)
                        .padding(horizontal = ContinuePill.PADDING_HORIZONTAL.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pill.showIcon) {
                        Image(
                            provider = ImageProvider(
                                if (isAnime) {
                                    R.drawable.continue_widget_ic_pill_anime
                                } else {
                                    R.drawable.continue_widget_ic_pill_manga
                                },
                            ),
                            contentDescription = null,
                            modifier = GlanceModifier.size(ContinuePill.ICON_SIZE.dp),
                        )
                        Spacer(GlanceModifier.width(ContinuePill.ICON_GAP.dp))
                    }
                    Text(
                        text = pill.text,
                        style = TextStyle(
                            color = ContinueColors.onGold,
                            fontSize = pill.fontSize.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Nothing to continue (choice 5A): a message and «Open AniTenshi»; in a 4×1 the whole widget opens the app. */
@Composable
private fun ContinueWidgetEmpty(isAnime: Boolean, compact: Boolean) {
    val context = LocalContext.current
    val modifier = ContainerModifier.clickable(actionStartActivity(openAppIntent(context)))
    val title = context.stringResource(TLMR.strings.anitenshi_widget_nothing_to_continue)
    if (compact) {
        Row(
            modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                provider = ImageProvider(R.drawable.continue_widget_ic_logo),
                contentDescription = null,
                modifier = GlanceModifier.size(40.dp),
            )
            Spacer(GlanceModifier.width(14.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(text = title, style = MessageTitleStyle, maxLines = 1)
                Text(
                    text = context.stringResource(TLMR.strings.anitenshi_widget_tap_to_open),
                    style = MessageTextStyle,
                    maxLines = 1,
                )
            }
        }
        return
    }
    Column(
        modifier = modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            provider = ImageProvider(R.drawable.continue_widget_ic_logo),
            contentDescription = null,
            modifier = GlanceModifier.size(40.dp),
        )
        Spacer(GlanceModifier.height(6.dp))
        Text(text = title, style = MessageTitleStyle.copy(textAlign = TextAlign.Center), maxLines = 1)
        Spacer(GlanceModifier.height(4.dp))
        Text(
            text = context.stringResource(
                if (isAnime) TLMR.strings.anitenshi_widget_empty_anime else TLMR.strings.anitenshi_widget_empty_manga,
            ),
            style = MessageTextStyle.copy(textAlign = TextAlign.Center),
            maxLines = 2,
        )
        Spacer(GlanceModifier.height(12.dp))
        Box(
            modifier = GlanceModifier
                .height(36.dp)
                .background(ImageProvider(R.drawable.continue_widget_button))
                .cornerRadius(18.dp)
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = context.stringResource(TLMR.strings.anitenshi_widget_open_app),
                style = TextStyle(color = ContinueColors.onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }
    }
}

/** App lock on (choice 6A): no covers and no titles, a tap opens the app, which asks to unlock. */
@Composable
fun ContinueWidgetLocked() {
    val context = LocalContext.current
    val compact = LocalSize.current.let {
        ContinueWidgetLayout.of(it.width.value, it.height.value).mode == ContinueWidgetMode.ROW
    }
    val modifier = ContainerModifier.clickable(actionStartActivity(openAppIntent(context)))
    val title = context.stringResource(TLMR.strings.anitenshi_widget_locked)
    val text = context.stringResource(TLMR.strings.anitenshi_widget_tap_to_unlock)
    if (compact) {
        Row(
            modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LockCircle(size = 44f)
            Spacer(GlanceModifier.width(14.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(text = title, style = MessageTitleStyle, maxLines = 1)
                Text(text = text, style = MessageTextStyle, maxLines = 1)
            }
        }
        return
    }
    Column(
        modifier = modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LockCircle(size = 52f)
        Spacer(GlanceModifier.height(10.dp))
        Text(text = title, style = MessageTitleStyle.copy(textAlign = TextAlign.Center), maxLines = 1)
        Spacer(GlanceModifier.height(4.dp))
        Text(text = text, style = MessageTextStyle.copy(textAlign = TextAlign.Center), maxLines = 1)
    }
}

@Composable
private fun LockCircle(size: Float) {
    Box(
        modifier = GlanceModifier
            .size(size.dp)
            .background(ImageProvider(R.drawable.continue_widget_circle))
            .cornerRadius((size / 2).dp),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(R.drawable.continue_widget_ic_lock),
            contentDescription = null,
            modifier = GlanceModifier.size((size / 2).dp),
        )
    }
}

private val MessageTitleStyle = TextStyle(color = ContinueColors.title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
private val MessageTextStyle = TextStyle(color = ContinueColors.secondary, fontSize = 12.5.sp)

/** «Episode 5 · 12 min left» once started, otherwise «Episode 5 · 3 left». */
private fun Context.rowDetail(isAnime: Boolean, item: ContinueWidgetItem): String {
    val number = item.number?.let {
        stringResource(
            if (isAnime) TLMR.strings.anitenshi_widget_episode else TLMR.strings.anitenshi_widget_chapter,
            it,
        )
    }
    val minutes = item.minutesLeft
    val detail = if (minutes != null) {
        pluralStringResource(TLMR.plurals.anitenshi_widget_minutes_left, minutes, minutes)
    } else {
        val left = item.remaining.toInt()
        pluralStringResource(
            if (isAnime) TLMR.plurals.anitenshi_episodes_left else TLMR.plurals.anitenshi_chapters_left,
            left,
            left,
        )
    }
    return listOfNotNull(number, detail).joinToString(DETAIL_SEPARATOR)
}

/** For TalkBack: «Resume Frieren, episode 5» or «Continue One Piece, chapter 1165». */
private fun Context.continueDescription(isAnime: Boolean, item: ContinueWidgetItem): String {
    val number = item.number ?: return item.title
    return stringResource(
        if (isAnime) TLMR.strings.anitenshi_widget_resume_episode else TLMR.strings.anitenshi_widget_continue_chapter,
        item.title,
        number,
    )
}

private const val DETAIL_SEPARATOR = " · "

/** Opens the app as its icon does: back where the user left it (the lock asks to unlock first). */
private fun openAppIntent(context: Context): Intent {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?: Intent(context, Class.forName(Constants.MAIN_ACTIVITY))
    return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/** Plays the next episode or opens the next chapter, as the Home does (choice 2A): see MainActivity. */
private fun continueIntent(context: Context, isAnime: Boolean, id: Long): Intent =
    Intent(context, Class.forName(Constants.MAIN_ACTIVITY)).apply {
        action = if (isAnime) Constants.SHORTCUT_CONTINUE_ANIME else Constants.SHORTCUT_CONTINUE_MANGA
        putExtra(if (isAnime) Constants.ANIME_EXTRA else Constants.MANGA_EXTRA, id)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)

        // One action per title: https://issuetracker.google.com/issues/238793260
        addCategory(id.toString())
    }
