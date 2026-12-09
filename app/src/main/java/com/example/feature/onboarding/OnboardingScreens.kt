package com.example.feature.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.example.ui.components.SaWLimSnackbarHost
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.AuroraBackground
import com.example.ui.components.FolderLockIllustration
import com.example.ui.components.FolderStarIllustration
import com.example.ui.components.GradientButton
import com.example.ui.components.OnboardingDots
import com.example.ui.components.PageCheckIllustration
import com.example.ui.components.ReadPdfIllustration
import com.example.ui.components.SplashHeroIllustration
import com.example.ui.components.SplashWavesBackground
import com.example.ui.components.rememberAnimationsEnabled
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.SaWLimTheme
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onboardingDone: Boolean?,
    hasPendingExternalUri: Boolean = false,
    onNavigateToHome: () -> Unit,
    onNavigateToOnboarding: () -> Unit
) {
    val animationsEnabled = rememberAnimationsEnabled()
    var heroVisible by remember { mutableStateOf(!animationsEnabled) }
    var navigated by remember { mutableStateOf(false) }

    fun triggerNavigate() {
        if (navigated || onboardingDone == null || hasPendingExternalUri) return
        navigated = true
        if (onboardingDone) onNavigateToHome() else onNavigateToOnboarding()
    }

    LaunchedEffect(onboardingDone, hasPendingExternalUri) {
        heroVisible = true
        if (onboardingDone != null && !hasPendingExternalUri) {
            delay(1800L)
            triggerNavigate()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SaWLimColors.Background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { triggerNavigate() }
            )
    ) {
        AuroraBackground(heightFraction = 0.45f)
        SplashWavesBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(0.28f))
            AnimatedVisibility(
                visible = heroVisible,
                enter = fadeIn(animationSpec = tween(durationMillis = if (animationsEnabled) 400 else 0))
            ) {
                SplashHeroIllustration()
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.splash_title),
                style = SaWLimTextStyles.HeroTitle,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.splash_subtitle),
                style = SaWLimTextStyles.SplashSubtitle,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.weight(0.45f))
        }
    }
}

@Composable
fun Onboarding1Screen(
    onNext: () -> Unit,
    onSkip: () -> Unit
) {
    var dragged by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SaWLimColors.Background)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { _, dragAmount ->
                    if (dragAmount < -40f && !dragged) {
                        dragged = true
                        onNext()
                    }
                }
            }
    ) {
        AuroraBackground(heightFraction = 0.45f)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
        ) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("onboarding_skip_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_skip),
                        style = SaWLimTextStyles.Link
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SaWLimDimens.HeroIllustrationHeight),
                contentAlignment = Alignment.Center
            ) {
                ReadPdfIllustration()
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.onboarding_1_title),
                style = SaWLimTextStyles.HeroTitle
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.onboarding_1_body),
                style = SaWLimTextStyles.Body
            )

            Spacer(Modifier.weight(1f, fill = true))
            Spacer(Modifier.height(24.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                OnboardingDots(count = 3, activeIndex = 0)
            }
            Spacer(Modifier.height(24.dp))
            GradientButton(
                text = stringResource(R.string.action_next),
                onClick = onNext,
                showTrailingArrow = true,
                modifier = Modifier.fillMaxWidth(),
                testTag = "onboarding_next_button"
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun Onboarding2Screen(
    onGetStarted: () -> Unit,
    onSkip: () -> Unit
) {
    var dragged by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SaWLimColors.Background)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { _, dragAmount ->
                    if (dragAmount < -40f && !dragged) {
                        dragged = true
                        onGetStarted()
                    }
                }
            }
    ) {
        AuroraBackground(heightFraction = 0.45f)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
        ) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("onboarding_skip_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_skip),
                        style = SaWLimTextStyles.Link
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SaWLimDimens.HeroIllustrationHeight),
                contentAlignment = Alignment.Center
            ) {
                FolderStarIllustration()
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.onboarding_2_title),
                style = SaWLimTextStyles.HeroTitle
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.onboarding_2_body),
                style = SaWLimTextStyles.Body
            )

            Spacer(Modifier.weight(1f, fill = true))
            Spacer(Modifier.height(24.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                OnboardingDots(count = 3, activeIndex = 1)
            }
            Spacer(Modifier.height(24.dp))
            GradientButton(
                text = stringResource(R.string.action_get_started),
                onClick = onGetStarted,
                showTrailingArrow = false,
                modifier = Modifier.fillMaxWidth(),
                testTag = "onboarding_get_started_button"
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun AllowAccessScreen(
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onAllowAccess: () -> Unit,
    onPickFilesDirectly: () -> Unit = {},
    onContinue: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SaWLimColors.Background)
    ) {
        AuroraBackground(heightFraction = 0.42f)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
        ) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onContinue,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_skip),
                        style = SaWLimTextStyles.Link
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                contentAlignment = Alignment.Center
            ) {
                FolderLockIllustration()
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.permission_title),
                style = SaWLimTextStyles.HeroTitle
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.permission_body),
                style = SaWLimTextStyles.Body
            )

            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SaWLimColors.PermissionFill)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = SaWLimColors.TextSecondary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        text = stringResource(R.string.permission_card_title),
                        style = SaWLimTextStyles.PermissionTitle
                    )
                    Text(
                        text = stringResource(R.string.permission_card_subtitle),
                        style = SaWLimTextStyles.Caption
                    )
                }
            }

            Spacer(Modifier.weight(1f, fill = true))
            Spacer(Modifier.height(20.dp))

            GradientButton(
                text = stringResource(R.string.action_allow_access),
                onClick = onAllowAccess,
                modifier = Modifier.fillMaxWidth(),
                testTag = "allow_access_button"
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onPickFilesDirectly,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("pick_files_directly_button")
            ) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_pick_files_directly))
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TextButton(
                    onClick = onContinue,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("not_now_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_not_now),
                        style = SaWLimTextStyles.Body.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = SaWLimColors.TextSecondary
                        )
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        SaWLimSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

@Composable
fun AllSetScreen(
    onFinish: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SaWLimColors.Background)
    ) {
        AuroraBackground(heightFraction = 0.45f)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
        ) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onFinish,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_get_started),
                        style = SaWLimTextStyles.Link.copy(color = SaWLimColors.GradientEnd)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SaWLimDimens.HeroIllustrationHeight),
                contentAlignment = Alignment.Center
            ) {
                PageCheckIllustration()
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.all_set_title),
                style = SaWLimTextStyles.HeroTitle
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.all_set_body),
                style = SaWLimTextStyles.Body
            )

            Spacer(Modifier.weight(1f, fill = true))
            Spacer(Modifier.height(24.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                OnboardingDots(count = 3, activeIndex = 2)
            }
            Spacer(Modifier.height(24.dp))
            GradientButton(
                text = stringResource(R.string.action_lets_go),
                onClick = onFinish,
                showTrailingArrow = true,
                modifier = Modifier.fillMaxWidth(),
                testTag = "all_set_lets_go_button"
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OnboardingPreview() {
    SaWLimTheme {
        Onboarding1Screen(onNext = {}, onSkip = {})
    }
}
