/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */



package com.nikhil.yt.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.PlaybackException
import android.widget.Toast
import com.nikhil.yt.R
import com.nikhil.yt.constants.InnerTubeCookieKey
import com.nikhil.yt.innertube.utils.parseCookieString
import com.nikhil.yt.playback.PlaybackFailureClassifier
import com.nikhil.yt.playback.PlaybackFailureKind
import com.nikhil.yt.playback.PlaybackAccessNotice
import com.nikhil.yt.playback.playbackAccessNotice
import com.nikhil.yt.playback.playbackErrorDetails
import com.nikhil.yt.utils.httpFailureStatus
import com.nikhil.yt.utils.rememberPreference

@Composable
internal fun PlaybackErrorOverlay(
    mediaId: String?,
    error: PlaybackException?,
    visible: Boolean,
    retry: () -> Unit,
) {
    var dismissed by remember(mediaId, error) { mutableStateOf(false) }
    if (visible && error != null && !dismissed) {
        PlaybackError(error = error, retry = retry, onDismiss = { dismissed = true })
    }
}

@Composable
fun PlaybackError(
    error: PlaybackException,
    retry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val fallbackUnknown = stringResource(R.string.error_unknown)
    val fallbackNoStream = stringResource(R.string.error_no_stream)
    val retryText = stringResource(R.string.retry)
    val copyText = stringResource(R.string.copy)
    val copiedText = stringResource(R.string.copied)
    val restrictedTitle =
        stringResource(R.string.error_youtube_network_restricted_title)
    val restrictedDescription =
        stringResource(R.string.error_youtube_network_restricted_description)
    val recommendationTitle =
        stringResource(R.string.error_youtube_network_restricted_recommendation_title)
    val recommendation =
        stringResource(R.string.error_youtube_network_restricted_recommendation)
    val restrictedTechnical =
        stringResource(R.string.error_youtube_network_restricted_technical)
    val (cookie) = rememberPreference(InnerTubeCookieKey, "")
    val authenticated = remember(cookie) { "SAPISID" in parseCookieString(cookie) }
    val failureKind = remember(error, authenticated) {
        PlaybackFailureClassifier.classify(error, authenticated)
    }
    val httpCode = error.httpFailureStatus()
    val accessNotice = remember(error, failureKind) { playbackAccessNotice(error, failureKind) }
    val isYouTubeBotCheck = failureKind == PlaybackFailureKind.BOT_CHECK ||
        accessNotice == PlaybackAccessNotice.SERVER_CHALLENGE
    val accessTitle = when (accessNotice) {
        PlaybackAccessNotice.ROUTE_COOLDOWN, PlaybackAccessNotice.RATE_LIMIT ->
            stringResource(R.string.error_playback_wait_title)
        PlaybackAccessNotice.SERVER_CHALLENGE -> restrictedTitle
        PlaybackAccessNotice.ACCESS_PAUSED, PlaybackAccessNotice.HTTP_REFUSED ->
            stringResource(R.string.error_playback_refused_title)
        null -> null
    }
    val accessReason = when (accessNotice) {
        PlaybackAccessNotice.ROUTE_COOLDOWN -> stringResource(R.string.error_playback_route_cooldown)
        PlaybackAccessNotice.RATE_LIMIT -> stringResource(R.string.error_playback_rate_limit)
        PlaybackAccessNotice.SERVER_CHALLENGE -> stringResource(R.string.error_playback_challenge_wait)
        PlaybackAccessNotice.ACCESS_PAUSED -> stringResource(R.string.error_playback_access_paused)
        PlaybackAccessNotice.HTTP_REFUSED -> stringResource(R.string.error_playback_http_refused)
        null -> null
    }
    val title = accessTitle ?: when (failureKind) {
        PlaybackFailureKind.AUTH_REQUIRED -> stringResource(R.string.error_auth_required_title)
        PlaybackFailureKind.AGE_RESTRICTED -> stringResource(R.string.error_age_restricted_title)
        PlaybackFailureKind.ACCESS_RESTRICTED -> stringResource(R.string.error_access_restricted_title)
        PlaybackFailureKind.NETWORK -> stringResource(R.string.error_network_problem_title)
        PlaybackFailureKind.BOT_CHECK -> restrictedTitle
        PlaybackFailureKind.UNAVAILABLE -> stringResource(R.string.error_track_unavailable_title)
        PlaybackFailureKind.GENERIC -> fallbackUnknown
    }
    val reason = accessReason ?: 
        when {
            isYouTubeBotCheck -> restrictedDescription
            failureKind == PlaybackFailureKind.UNAVAILABLE -> stringResource(R.string.error_track_unavailable_description)
            failureKind == PlaybackFailureKind.AUTH_REQUIRED -> stringResource(R.string.error_auth_required_description)
            failureKind == PlaybackFailureKind.AGE_RESTRICTED -> stringResource(R.string.error_age_restricted_description)
            failureKind == PlaybackFailureKind.ACCESS_RESTRICTED -> stringResource(R.string.error_access_restricted_description)
            failureKind == PlaybackFailureKind.NETWORK -> stringResource(R.string.error_network_problem_description)
            httpCode in setOf(403, 404, 410, 416) -> fallbackNoStream
            error.errorCode in setOf(
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            ) -> "$fallbackUnknown (code ${error.errorCode})"
            httpCode != null -> "$fallbackUnknown (HTTP $httpCode)"
            else -> fallbackUnknown
        }

    val rawDetails = remember(error, failureKind) {
        playbackErrorDetails(error, error.errorCode, failureKind)
    }
    val visibleDetails = if (isYouTubeBotCheck) {
        "$restrictedTechnical\nCode: ${error.errorCode}"
    } else {
        rawDetails
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.86f),
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.85f)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.info),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 6,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }

                if (isYouTubeBotCheck && accessNotice == null) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.09f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = recommendationTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = recommendation,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.92f),
                            )
                        }
                    }
                }

                if (failureKind == PlaybackFailureKind.GENERIC || isYouTubeBotCheck || accessNotice != null) Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.06f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = visibleDetails,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.92f),
                        modifier = Modifier.padding(12.dp),
                        maxLines = if (isYouTubeBotCheck) 3 else 12,
                        overflow = TextOverflow.Clip,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.dismiss), color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                    OutlinedButton(
                        onClick = retry,
                        colors =
                            ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                    ) {
                        Text(text = retryText)
                    }

                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(rawDetails))
                            Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
                        },
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onErrorContainer,
                                contentColor = MaterialTheme.colorScheme.errorContainer,
                            ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.select_all),
                            contentDescription = null,
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                        Text(text = copyText)
                    }
                }
            }
        }
    }

}
