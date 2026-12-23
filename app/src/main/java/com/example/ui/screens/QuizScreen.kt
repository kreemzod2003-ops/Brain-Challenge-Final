package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Filter2
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.GameRepository
import com.example.data.RoundPlayMode
import com.example.data.questions.QuestionBank
import com.example.model.PlayerShopInventory
import com.example.model.Question
import com.example.model.QuestionCategory
import com.example.ui.QuizSessionState
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.GlowActionButton
import com.example.ui.components.LocalGameHaptics
import com.example.ui.components.LocalGameSound
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.ObsidianSecondaryButton
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonWrong
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberContainer
import com.example.ui.theme.EmberGlow
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KnowledgePurple
import com.example.ui.theme.LogicRedOrange
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RiddlesLightPurple
import com.example.ui.theme.RoseObservation
import com.example.ui.theme.ScienceBrightBlue
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.VioletMystery

@Composable
fun QuizScreen(
    quizState: QuizSessionState,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    onSelectChoice: (Int) -> Unit,
    onUseHint: () -> Unit,
    onToggleSound: () -> Unit,
    onNextQuestion: () -> Unit,
    onExitToHome: () -> Unit,
    onOpenSettings: () -> Unit,
    shopInventory: PlayerShopInventory = PlayerShopInventory.emptyFor(""),
    onUseRemoveTwo: () -> Unit = {},
    onUseExtraTime: () -> Unit = {}
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    val gameSound = LocalGameSound.current
    val gameHaptics = LocalGameHaptics.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    BackHandler {
        onExitToHome()
    }

    ObsidianBackdrop(showHorizonGlow = true) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            if (quizState.isVaultMastered) {
                VaultMasteredContent(
                    remainingUnseen = quizState.notEnoughUnseenRemaining,
                    onBackHome = onExitToHome,
                    onOpenSettings = onOpenSettings,
                    hapticsEnabled = hapticsEnabled
                )
            } else {
                val question = quizState.currentQuestion
                val total = quizState.questions.size.coerceAtLeast(1)
                val targetProgress = ((quizState.currentIndex + 1).toFloat() / total.toFloat()).coerceIn(0f, 1f)
                val animatedProgress by animateFloatAsState(
                    targetValue = targetProgress,
                    animationSpec = tween(durationMillis = 360),
                    label = "quizProgress"
                )

                val modeHeader = when (val mode = quizState.playMode) {
                    is RoundPlayMode.Standard -> strings.roundLabel(quizState.roundNumber)
                    is RoundPlayMode.CategoryFocus -> mode.category.displayName(language)
                    is RoundPlayMode.DailyChallenge -> strings.dailyChallengeModeLabel
                }

                Column(
                    modifier = Modifier
                        .widthIn(max = 580.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    // Header: Back, Round + Question X/10, Timer Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MidnightSurface.copy(alpha = 0.9f),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (hapticsEnabled) gameHaptics.vibrateMenuNav()
                                    gameSound.playMenuNav()
                                    onExitToHome()
                                }
                                .testTag("quiz_back_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = strings.navigateBackDesc,
                                    tint = StarlightWhite
                                )
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = modeHeader,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = StarlightWhite
                            )
                            Text(
                                text = strings.questionSimpleProgress(quizState.currentIndex + 1, total),
                                style = MaterialTheme.typography.labelMedium,
                                color = MistSilver
                            )
                        }

                        CountdownTimerPill(
                            secondsRemaining = quizState.secondsRemaining,
                            timerText = strings.secondsUnit(quizState.secondsRemaining)
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // Glowing Horizontal Progress Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(ElevatedSlate)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress)
                                .height(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(EmberOrange, EmberGlow, MoltenGold)
                                    )
                                )
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // Compact Correct / Wrong / Score HUD Row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        HudBadge(
                            label = strings.correctHud,
                            value = "${quizState.correctCount}",
                            accent = EmeraldCorrect,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quiz_correct_count")
                        )
                        HudBadge(
                            label = strings.wrongHud,
                            value = "${quizState.wrongCount}",
                            accent = CrimsonWrong,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quiz_wrong_count")
                        )
                        HudBadge(
                            label = strings.scoreHud,
                            value = "${quizState.roundScore}",
                            accent = MoltenGold,
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("quiz_score_value")
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    if (question != null) {
                        AnimatedContent(
                            targetState = question.id,
                            transitionSpec = {
                                val dir = if (isRtl) -1 else 1
                                (slideInHorizontally(animationSpec = tween(260)) { dir * it / 4 } + fadeIn(tween(220)))
                                    .togetherWith(
                                        slideOutHorizontally(animationSpec = tween(200)) { -dir * it / 4 } + fadeOut(tween(180))
                                    )
                            },
                            label = "questionTransition"
                        ) {
                            QuestionCardAndChoices(
                                question = question,
                                roundDifficultyText = difficultyLabelForRound(quizState.roundNumber, strings),
                                currentStreak = quizState.currentStreak,
                                quizState = quizState,
                                onSelectChoice = onSelectChoice
                            )
                        }

                        AnimatedVisibility(visible = quizState.activeQuestionClue != null && !quizState.isAnswerRevealed) {
                            val clueText = quizState.activeQuestionClue.orEmpty()
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = EmberContainer.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                                    .testTag("quiz_hint_clue_card")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lightbulb,
                                        contentDescription = strings.coins.shop.hintClueHeader,
                                        tint = MoltenGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = clueText,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = StarlightWhite
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = quizState.isAnswerRevealed) {
                            val isCorrect = quizState.selectedChoiceIndex == question.correctIndex
                            Column(modifier = Modifier.padding(top = 14.dp)) {
                                GlassSurfaceCard(
                                    cornerRadius = 18.dp,
                                    borderColor = if (isCorrect) EmeraldCorrect.copy(alpha = 0.65f) else CrimsonWrong.copy(alpha = 0.65f),
                                    glowAccent = if (isCorrect) EmeraldCorrect else CrimsonWrong,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = when {
                                                    isCorrect -> strings.answerCorrectBanner(quizState.lastEarnedPoints)
                                                    quizState.isTimedOut -> strings.answerTimedOutBanner
                                                    else -> strings.answerWrongBanner
                                                },
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (isCorrect) EmeraldCorrect else CrimsonWrong
                                            )
                                            if (quizState.currentStreak >= 2 && isCorrect) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.LocalFireDepartment,
                                                        contentDescription = null,
                                                        tint = MoltenGold,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = strings.streakMultiplier(quizState.currentStreak),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MoltenGold
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        if (!isCorrect) {
                                            val correctChoiceText = question
                                                .localizedChoices(language)
                                                .getOrElse(question.correctIndex) { "" }
                                            if (correctChoiceText.isNotBlank()) {
                                                Text(
                                                    text = strings.quizCorrectAnswerReveal(correctChoiceText),
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = EmeraldCorrect,
                                                    modifier = Modifier.testTag("quiz_correct_answer_text")
                                                )
                                                Spacer(Modifier.height(4.dp))
                                            }
                                        }
                                        Text(
                                            text = question.localizedExplanation(language),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = StarlightWhite.copy(alpha = 0.92f),
                                            modifier = Modifier.testTag("quiz_explanation_text")
                                        )
                                    }
                                }

                                Spacer(Modifier.height(14.dp))

                                val isLastQuestion = quizState.currentIndex + 1 >= quizState.questions.size
                                GlowActionButton(
                                    text = if (isLastQuestion) strings.viewRoundResultsButton else strings.nextQuestionButton,
                                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                    hapticsEnabled = hapticsEnabled,
                                    onClick = onNextQuestion,
                                    testTag = "quiz_next_button"
                                )
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        // Bottom Utility Row: Live Sound Mute & Independent Power-Up Pills (Hint, 50/50, +15s)
                        val shopStrings = strings.coins.shop
                        val totalHints = quizState.hintsRemaining + shopInventory.hintCount
                        val hintAvailable = totalHints > 0 &&
                            !quizState.isAnswerRevealed &&
                            quizState.activeQuestionClue == null
                        val totalRemoveTwo = quizState.removeTwoRemaining + shopInventory.removeTwoCount
                        val removeTwoAvailable = totalRemoveTwo > 0 &&
                            !quizState.isAnswerRevealed &&
                            quizState.eliminatedChoiceIndices.isEmpty()
                        val extraTimeAvailable = shopInventory.extraTimeCount > 0 &&
                            !quizState.isAnswerRevealed &&
                            !quizState.extraTimeUsedOnQuestion

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MidnightSurface.copy(alpha = 0.9f),
                                border = BorderStroke(1.dp, SlateBorder),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (hapticsEnabled) gameHaptics.vibrateButtonClick()
                                        onToggleSound()
                                    }
                                    .testTag("quiz_sound_toggle")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (soundEnabled) {
                                            Icons.AutoMirrored.Rounded.VolumeUp
                                        } else {
                                            Icons.AutoMirrored.Rounded.VolumeOff
                                        },
                                        contentDescription = strings.toggleSoundDesc,
                                        tint = if (soundEnabled) StarlightWhite else MistSilver
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                // HINT BUTTON: displays a helpful clue without removing any choices
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (hintAvailable) EmberContainer else MidnightSurface.copy(alpha = 0.65f),
                                    border = BorderStroke(
                                        1.1.dp,
                                        if (hintAvailable) MoltenGold.copy(alpha = 0.7f) else SlateBorder
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(50))
                                        .clickable(enabled = hintAvailable) {
                                            onUseHint()
                                        }
                                        .testTag("quiz_hint_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lightbulb,
                                            contentDescription = shopStrings.hintClueHeader,
                                            tint = if (hintAvailable) MoltenGold else MistSilver.copy(alpha = 0.45f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = shopStrings.hintPowerUpPill(totalHints),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (hintAvailable) StarlightWhite else MistSilver.copy(alpha = 0.45f),
                                            maxLines = 1
                                        )
                                    }
                                }

                                // REMOVE TWO ANSWERS BUTTON: eliminates 2 wrong choices without showing a clue
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (removeTwoAvailable) EmberContainer else MidnightSurface.copy(alpha = 0.65f),
                                    border = BorderStroke(
                                        1.1.dp,
                                        if (removeTwoAvailable) MoltenGold.copy(alpha = 0.7f) else SlateBorder
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(50))
                                        .clickable(enabled = removeTwoAvailable) {
                                            onUseRemoveTwo()
                                        }
                                        .testTag("quiz_remove_two_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Filter2,
                                            contentDescription = null,
                                            tint = if (removeTwoAvailable) MoltenGold else MistSilver.copy(alpha = 0.45f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = shopStrings.removeTwoPowerUpPill(totalRemoveTwo),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (removeTwoAvailable) StarlightWhite else MistSilver.copy(alpha = 0.45f),
                                            maxLines = 1
                                        )
                                    }
                                }

                                // Extra Time +15s (shown only if player already holds legacy stock)
                                if (shopInventory.extraTimeCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (extraTimeAvailable) EmeraldContainer else MidnightSurface.copy(alpha = 0.65f),
                                        border = BorderStroke(
                                            1.1.dp,
                                            if (extraTimeAvailable) EmeraldCorrect.copy(alpha = 0.7f) else SlateBorder
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(50))
                                            .clickable(enabled = extraTimeAvailable) {
                                                onUseExtraTime()
                                            }
                                            .testTag("quiz_extra_time_button")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreTime,
                                                contentDescription = null,
                                                tint = if (extraTimeAvailable) EmeraldCorrect else MistSilver.copy(alpha = 0.45f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                text = shopStrings.extraTimePowerUpPill(shopInventory.extraTimeCount),
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (extraTimeAvailable) StarlightWhite else MistSilver.copy(alpha = 0.45f),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionCardAndChoices(
    question: Question,
    roundDifficultyText: String,
    currentStreak: Int,
    quizState: QuizSessionState,
    onSelectChoice: (Int) -> Unit
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    val categoryAccent = when (question.category) {
        QuestionCategory.PUZZLES -> RiddlesLightPurple
        QuestionCategory.LOGIC -> LogicRedOrange
        QuestionCategory.MATHEMATICS -> MoltenGold
        QuestionCategory.SCIENCE -> ScienceBrightBlue
        QuestionCategory.GENERAL_KNOWLEDGE -> KnowledgePurple
        QuestionCategory.OBSERVATION -> RoseObservation
        QuestionCategory.TRICKY -> VioletMystery
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Modern Glass Question Card with glowing top ? emblem
        GlassSurfaceCard(
            cornerRadius = 24.dp,
            borderColor = EmberOrange.copy(alpha = 0.45f),
            glowAccent = EmberOrange,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = categoryAccent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, categoryAccent.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = question.category.displayName(language),
                            style = MaterialTheme.typography.labelSmall,
                            color = categoryAccent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    val shownDifficulty = if (quizState.playMode is RoundPlayMode.DailyChallenge) {
                        question.difficultyLevel.displayName(language)
                    } else {
                        "$roundDifficultyText • L${question.difficulty}"
                    }
                    Text(
                        text = shownDifficulty,
                        style = MaterialTheme.typography.labelMedium,
                        color = MistSilver
                    )
                }

                Spacer(Modifier.height(10.dp))

                Surface(
                    shape = CircleShape,
                    color = EmberContainer,
                    border = BorderStroke(1.5.dp, MoltenGold.copy(alpha = 0.85f)),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.background(
                            Brush.radialGradient(
                                colors = listOf(EmberOrange.copy(alpha = 0.35f), Color.Transparent)
                            )
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QuestionMark,
                            contentDescription = null,
                            tint = MoltenGold,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = question.localizedPrompt(language),
                    style = MaterialTheme.typography.headlineMedium,
                    color = StarlightWhite,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("quiz_question_prompt")
                )

                if (currentStreak >= 2 && !quizState.isAnswerRevealed) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = EmberOrange,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = strings.streakActive(currentStreak),
                            style = MaterialTheme.typography.labelMedium,
                            color = MoltenGold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        val letters = strings.choiceLetters
        val localizedChoices = question.localizedChoices(language)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            localizedChoices.forEachIndexed { index, choiceText ->
                val isEliminated = index in quizState.eliminatedChoiceIndices
                val isSelected = quizState.selectedChoiceIndex == index
                val isCorrectChoice = index == question.correctIndex
                val revealed = quizState.isAnswerRevealed

                val targetBg = when {
                    isEliminated -> MidnightSurface.copy(alpha = 0.35f)
                    !revealed -> MidnightSurface.copy(alpha = 0.88f)
                    isCorrectChoice -> EmeraldContainer
                    isSelected -> CrimsonContainer
                    else -> MidnightSurface.copy(alpha = 0.6f)
                }
                val targetBorder = when {
                    isEliminated -> SlateBorder.copy(alpha = 0.3f)
                    !revealed -> SlateBorder
                    isCorrectChoice -> EmeraldCorrect
                    isSelected -> CrimsonWrong
                    else -> SlateBorder.copy(alpha = 0.45f)
                }

                val bgColor by animateColorAsState(targetValue = targetBg, label = "choiceBg")
                val borderColor by animateColorAsState(targetValue = targetBorder, label = "choiceBorder")
                val choiceScale by animateFloatAsState(
                    targetValue = when {
                        revealed && (isCorrectChoice || isSelected) -> 1.02f
                        else -> 1f
                    },
                    label = "choiceScale"
                )

                Surface(
                    shape = RoundedCornerShape(50),
                    color = bgColor,
                    border = BorderStroke(1.3.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .graphicsLayer {
                            scaleX = choiceScale
                            scaleY = choiceScale
                        }
                        .alpha(if (isEliminated) 0.38f else 1f)
                        .clip(RoundedCornerShape(50))
                        .clickable(enabled = !revealed && !isEliminated) { onSelectChoice(index) }
                        .testTag("quiz_choice_$index")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = when {
                                revealed && isCorrectChoice -> EmeraldCorrect
                                revealed && isSelected -> CrimsonWrong
                                else -> EmberContainer
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    revealed && isCorrectChoice -> EmeraldCorrect
                                    revealed && isSelected -> CrimsonWrong
                                    else -> MoltenGold.copy(alpha = 0.6f)
                                }
                            ),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = letters.getOrElse(index) { "?" },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = when {
                                        revealed && (isCorrectChoice || isSelected) -> ObsidianVoid
                                        else -> MoltenGold
                                    }
                                )
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        Text(
                            text = choiceText,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = StarlightWhite,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )

                        Spacer(Modifier.width(10.dp))

                        if (revealed && isCorrectChoice) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = strings.correctHud,
                                tint = EmeraldCorrect
                            )
                        } else if (revealed && isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.wrongHud,
                                tint = CrimsonWrong
                            )
                        } else {
                            Spacer(Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CountdownTimerPill(
    secondsRemaining: Int,
    timerText: String
) {
    val isUrgent = secondsRemaining <= 5
    val transition = rememberInfiniteTransition(label = "urgentTimer")
    val pulseScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (isUrgent) 1.07f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "timerPulse"
    )
    val accent by animateColorAsState(
        targetValue = when {
            secondsRemaining <= 5 -> CrimsonWrong
            secondsRemaining <= 10 -> MoltenGold
            else -> EmberOrange
        },
        label = "timerAccent"
    )

    Surface(
        shape = RoundedCornerShape(50),
        color = MidnightSurface.copy(alpha = 0.92f),
        border = BorderStroke(1.5.dp, accent),
        modifier = Modifier
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            }
            .testTag("quiz_timer")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = timerText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = StarlightWhite
            )
        }
    }
}

@Composable
private fun HudBadge(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    GlassSurfaceCard(
        cornerRadius = 14.dp,
        borderColor = SlateBorder,
        glowAccent = accent,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MistSilver
            )
        }
    }
}

@Composable
private fun VaultMasteredContent(
    remainingUnseen: Int,
    onBackHome: () -> Unit,
    onOpenSettings: () -> Unit,
    hapticsEnabled: Boolean
) {
    val strings = LocalAppStrings.current
    val totalQuestions = QuestionBank.totalQuestionCount()
    val title = if (remainingUnseen == 0) {
        strings.vaultMasteredTitle
    } else {
        strings.notEnoughUnseenTitle
    }
    val body = if (remainingUnseen == 0) {
        strings.vaultMasteredBody(totalQuestions)
    } else {
        strings.notEnoughUnseenBody(
            remainingUnseen,
            GameRepository.QUESTIONS_PER_ROUND,
            totalQuestions
        )
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .widthIn(max = 500.dp)
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = EmberContainer,
            border = BorderStroke(1.5.dp, MoltenGold),
            modifier = Modifier.size(88.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = title,
                    tint = MoltenGold,
                    modifier = Modifier.size(44.dp)
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.displayMedium,
            color = StarlightWhite,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MistSilver,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))
        GlowActionButton(
            text = strings.resetInSettingsButton,
            hapticsEnabled = hapticsEnabled,
            onClick = onOpenSettings,
            testTag = "vault_mastered_settings"
        )
        Spacer(Modifier.height(12.dp))
        ObsidianSecondaryButton(
            text = strings.returnHomeButton,
            hapticsEnabled = hapticsEnabled,
            onClick = onBackHome,
            testTag = "vault_mastered_home"
        )
    }
}
