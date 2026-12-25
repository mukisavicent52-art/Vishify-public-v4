package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.onGoogleSignInClicked
import com.example.auth.sendPasswordReset
import com.example.auth.signInWithEmailPassword
import com.example.auth.signUpWithEmailPassword
import com.example.data.local.AuthRememberPreferences
import com.example.data.local.SettingsDataStore
import com.example.ui.theme.ErrorAccent

private object VishifyAuthPalette {
    val MintGreen = Color(0xFF70F0C4)
    val BrightMint = Color(0xFF45E6B0)
    val Teal = Color(0xFF16BFA5)
    val DeepTeal = Color(0xFF073F43)
    val Navy = Color(0xFF10182D)
    val DarkNavy = Color(0xFF080D1C)
    val DeepPurple = Color(0xFF21143D)
    val Violet = Color(0xFF8B5CF6)
    val White = Color(0xFFFFFFFF)
    val SecondaryText = Color(0xFFB8C3D5)
    val FieldFill = Color(0xBD212842)
    val FieldBorder = Color(0x886E7F9C)
    val FieldBorderFocused = Color(0xFF70F0C4)
    val PillFill = Color(0xC81E243B)
    val PillBorder = Color(0x668090AD)
    val TopMintWash = Color(0xFF5CE1B7)
    val TopTealMid = Color(0xFF18515A)
}

private enum class AuthStage { WELCOME, LOGIN, SIGN_UP }

object AuthFormValidation {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun validateSignIn(email: String, password: String): String? {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty()) return "Enter your email address."
        if (!EMAIL_REGEX.matches(cleanEmail)) return "Enter a valid email address."
        if (password.isEmpty()) return "Enter your password."
        return null
    }

    fun validateSignUp(
        fullName: String,
        email: String,
        password: String,
        confirmPassword: String
    ): String? {
        val cleanName = fullName.trim()
        val cleanEmail = email.trim()
        if (cleanName.length < 2) return "Enter your full name (at least 2 characters)."
        if (cleanEmail.isEmpty()) return "Enter your email address."
        if (!EMAIL_REGEX.matches(cleanEmail)) return "Enter a valid email address."
        if (password.length < 6) return "Password must be at least 6 characters."
        if (confirmPassword.isEmpty()) return "Confirm your password."
        if (password != confirmPassword) return "Passwords do not match."
        return null
    }

    fun validateQuickSignUp(
        fullName: String,
        email: String,
        password: String
    ): String? = validateSignUp(
        fullName = fullName,
        email = email,
        password = password,
        confirmPassword = password
    )
}

@Composable
fun SplashScreen() {
    val infiniteTransition = rememberInfiniteTransition(label = "vishify_splash")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo_pulse"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "splash_glow"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("vishify_splash_screen")
    ) {
        AuthAmbientBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .scale(pulseScale)
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    VishifyAuthPalette.MintGreen.copy(alpha = 0.34f * glowAlpha),
                                    Color.Transparent
                                )
                            ),
                            radius = size.maxDimension * 0.9f
                        )
                    }
                    .clip(RoundedCornerShape(24.dp))
                    .background(VishifyAuthPalette.Navy.copy(alpha = 0.85f))
                    .border(
                        width = 1.5.dp,
                        color = VishifyAuthPalette.MintGreen.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(24.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                VishifyNoteMark(modifier = Modifier.size(38.dp))
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = VishifyAuthPalette.White)) { append("Vishify ") }
                    withStyle(SpanStyle(color = VishifyAuthPalette.MintGreen)) { append("UG") }
                },
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp
            )

            Spacer(Modifier.height(26.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(0.55f, 1.0f, 0.7f, 0.9f, 0.5f).forEachIndexed { idx, base ->
                    val factor = if (idx % 2 == 0) glowAlpha else (1.4f - glowAlpha).coerceIn(0.4f, 1f)
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(20.dp * base * factor)
                            .clip(CircleShape)
                            .background(
                                if (idx % 2 == 0) VishifyAuthPalette.MintGreen else VishifyAuthPalette.Teal
                            )
                    )
                }
            }
        }
    }
}

@Composable
fun AuthScreen(
    initialRememberPrefs: AuthRememberPreferences = AuthRememberPreferences(),
    onAuthSuccess: () -> Unit,
    onContinueAsGuest: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val settingsDataStore = remember(context) { SettingsDataStore(context.applicationContext) }
    val savedRememberPrefs by settingsDataStore.authRememberFlow.collectAsStateWithLifecycle(
        initialValue = initialRememberPrefs
    )

    var stage by rememberSaveable { mutableStateOf(AuthStage.WELCOME) }
    var fullName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable {
        mutableStateOf(if (initialRememberPrefs.rememberMe) initialRememberPrefs.rememberedEmail else "")
    }
    var emailEditedByUser by rememberSaveable { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    val keepSession = savedRememberPrefs.rememberMe

    LaunchedEffect(savedRememberPrefs) {
        if (savedRememberPrefs.rememberMe &&
            !emailEditedByUser &&
            email.isBlank() &&
            savedRememberPrefs.rememberedEmail.isNotBlank()
        ) {
            email = savedRememberPrefs.rememberedEmail
        }
    }

    val navigateTo: (AuthStage) -> Unit = { target ->
        if (!isLoading) {
            keyboardController?.hide()
            errorMessage = null
            infoMessage = null
            stage = target
        }
    }

    BackHandler(enabled = stage != AuthStage.WELCOME) {
        when (stage) {
            AuthStage.SIGN_UP -> navigateTo(AuthStage.LOGIN)
            AuthStage.LOGIN -> navigateTo(AuthStage.WELCOME)
            AuthStage.WELCOME -> Unit
        }
    }

    val triggerPasswordReset: () -> Unit = reset@{
        if (isLoading) return@reset
        keyboardController?.hide()
        errorMessage = null
        infoMessage = null
        if (email.trim().isEmpty()) {
            errorMessage = "Enter your email address first to reset your password."
            return@reset
        }
        isLoading = true
        sendPasswordReset(
            email = email,
            onSuccess = { msg ->
                isLoading = false
                infoMessage = msg
            },
            onError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            scope = scope
        )
    }

    val triggerGoogleSignIn: () -> Unit = google@{
        if (isLoading) return@google
        keyboardController?.hide()
        errorMessage = null
        infoMessage = null
        isLoading = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            onAuthCancelled = {
                isLoading = false
                infoMessage = "Google sign-in was cancelled."
            },
            onPrepareSession = {
                if (!keepSession) {
                    settingsDataStore.persistAuthRememberState(enabled = false, email = null)
                }
            },
            onPersistSession = { resolvedEmail ->
                settingsDataStore.persistAuthRememberState(
                    enabled = keepSession,
                    email = resolvedEmail
                )
            },
            onFirstSignUpDetected = { uid ->
                settingsDataStore.markFirstSignUpPending(uid)
            }
        )
    }

    val submitLogin: () -> Unit = login@{
        if (isLoading) return@login
        keyboardController?.hide()
        errorMessage = null
        infoMessage = null
        val validationError = AuthFormValidation.validateSignIn(email = email, password = password)
        if (validationError != null) {
            errorMessage = validationError
            return@login
        }
        isLoading = true
        signInWithEmailPassword(
            email = email.trim(),
            password = password,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            onPrepareSession = {
                if (!keepSession) {
                    settingsDataStore.persistAuthRememberState(enabled = false, email = null)
                }
            },
            onPersistSession = { resolvedEmail ->
                settingsDataStore.persistAuthRememberState(
                    enabled = keepSession,
                    email = resolvedEmail
                )
            }
        )
    }

    val submitSignUp: () -> Unit = signUp@{
        if (isLoading) return@signUp
        keyboardController?.hide()
        errorMessage = null
        infoMessage = null
        val validationError = AuthFormValidation.validateQuickSignUp(
            fullName = fullName,
            email = email,
            password = password
        )
        if (validationError != null) {
            errorMessage = validationError
            return@signUp
        }
        isLoading = true
        signUpWithEmailPassword(
            displayName = fullName.trim(),
            email = email.trim(),
            password = password,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            onPrepareSession = {
                if (!keepSession) {
                    settingsDataStore.persistAuthRememberState(enabled = false, email = null)
                }
            },
            onPersistSession = { resolvedEmail ->
                settingsDataStore.persistAuthRememberState(
                    enabled = keepSession,
                    email = resolvedEmail
                )
            },
            onFirstSignUpDetected = { uid ->
                settingsDataStore.markFirstSignUpPending(uid)
            }
        )
    }

    AnimatedContent(
        targetState = stage,
        transitionSpec = {
            val forward = targetState.ordinal >= initialState.ordinal
            val enterSlide = slideInHorizontally(
                animationSpec = tween(260, easing = FastOutSlowInEasing)
            ) { width -> if (forward) width / 6 else -width / 6 }
            val exitSlide = slideOutHorizontally(
                animationSpec = tween(220, easing = FastOutSlowInEasing)
            ) { width -> if (forward) -width / 6 else width / 6 }
            (fadeIn(tween(260)) + enterSlide).togetherWith(fadeOut(tween(180)) + exitSlide)
        },
        label = "vishify_auth_stage"
    ) { currentStage ->
        when (currentStage) {
            AuthStage.WELCOME -> WelcomeScreen(
                onStartListening = { navigateTo(AuthStage.LOGIN) },
                onExploreAsGuest = onContinueAsGuest
            )

            AuthStage.LOGIN -> AuthFormScreen(
                isSignUp = false,
                fullName = fullName,
                email = email,
                password = password,
                passwordVisible = passwordVisible,
                isLoading = isLoading,
                errorMessage = errorMessage,
                infoMessage = infoMessage,
                onBack = { navigateTo(AuthStage.WELCOME) },
                onFullNameChange = { fullName = it; errorMessage = null },
                onEmailChange = {
                    email = it.replace("\r", "").replace("\n", "")
                    emailEditedByUser = true
                    errorMessage = null
                },
                onPasswordChange = {
                    password = it.replace("\r", "").replace("\n", "")
                    errorMessage = null
                },
                onTogglePasswordVisible = { passwordVisible = !passwordVisible },
                onForgotPassword = triggerPasswordReset,
                onSubmit = submitLogin,
                onGoogleSignIn = triggerGoogleSignIn,
                onGuestClick = onContinueAsGuest,
                onSwitchMode = { navigateTo(AuthStage.SIGN_UP) }
            )

            AuthStage.SIGN_UP -> AuthFormScreen(
                isSignUp = true,
                fullName = fullName,
                email = email,
                password = password,
                passwordVisible = passwordVisible,
                isLoading = isLoading,
                errorMessage = errorMessage,
                infoMessage = infoMessage,
                onBack = { navigateTo(AuthStage.LOGIN) },
                onFullNameChange = { fullName = it; errorMessage = null },
                onEmailChange = {
                    email = it.replace("\r", "").replace("\n", "")
                    emailEditedByUser = true
                    errorMessage = null
                },
                onPasswordChange = {
                    password = it.replace("\r", "").replace("\n", "")
                    errorMessage = null
                },
                onTogglePasswordVisible = { passwordVisible = !passwordVisible },
                onForgotPassword = triggerPasswordReset,
                onSubmit = submitSignUp,
                onGoogleSignIn = triggerGoogleSignIn,
                onGuestClick = onContinueAsGuest,
                onSwitchMode = { navigateTo(AuthStage.LOGIN) }
            )
        }
    }
}

@Composable
private fun WelcomeScreen(
    onStartListening: () -> Unit,
    onExploreAsGuest: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.welcome_headphones_hero_1798178633806)
    } else {
        null
    }

    val infiniteTransition = rememberInfiniteTransition(label = "welcome_ambient")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VishifyAuthPalette.DarkNavy)
            .testTag("vishify_welcome_screen")
    ) {
        // Full-bleed editorial portrait matching the reference Welcome screen
        AsyncImage(
            model = R.drawable.welcome_headphones_hero_1798178633806,
            contentDescription = "Vishify UG listener wearing glowing headphones",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize()
        )

        // Seamless bottom gradient fade into deep navy & purple for crisp text contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.48f to Color.Transparent,
                        0.67f to VishifyAuthPalette.Navy.copy(alpha = 0.68f),
                        0.84f to VishifyAuthPalette.Navy.copy(alpha = 0.94f),
                        1.0f to VishifyAuthPalette.DeepPurple
                    )
                )
        )

        // Bottom-left typography and primary glowing mint pill button (clean & minimal)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = "Welcome to",
                color = VishifyAuthPalette.White,
                fontSize = 44.sp,
                lineHeight = 46.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.1).sp
            )
            Text(
                text = "Vishify UG",
                color = VishifyAuthPalette.MintGreen,
                fontSize = 44.sp,
                lineHeight = 46.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.1).sp
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = "Your personal space for Ugandan sound",
                color = VishifyAuthPalette.SecondaryText,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal
            )

            Spacer(Modifier.height(28.dp))

            MintGlowButton(
                text = "Start listening",
                isLoading = false,
                glowAlpha = glowPulse,
                onClick = onStartListening,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("welcome_start_listening_button")
            )

            Spacer(Modifier.height(6.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TextButton(
                    onClick = onExploreAsGuest,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("continue_guest_button")
                ) {
                    Text(
                        text = "Explore as Guest",
                        color = VishifyAuthPalette.SecondaryText.copy(alpha = 0.88f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthFormScreen(
    isSignUp: Boolean,
    fullName: String,
    email: String,
    password: String,
    passwordVisible: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    onBack: () -> Unit,
    onFullNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onTogglePasswordVisible: () -> Unit,
    onForgotPassword: () -> Unit,
    onSubmit: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onGuestClick: () -> Unit,
    onSwitchMode: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag(if (isSignUp) "vishify_signup_screen" else "vishify_login_screen")
    ) {
        val screenHeight = maxHeight
        AuthAmbientBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .heightIn(min = screenHeight)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Spacer(Modifier.height(6.dp))

                // Top bar: back arrow left + Vishify UG mint mark right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onBack,
                        enabled = !isLoading,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("auth_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = VishifyAuthPalette.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VishifyNoteMark(modifier = Modifier.size(24.dp))
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = VishifyAuthPalette.White)) { append("Vishify ") }
                                withStyle(SpanStyle(color = VishifyAuthPalette.MintGreen)) { append("UG") }
                            },
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp
                        )
                    }
                }

                Spacer(Modifier.height(if (isSignUp) 18.dp else 24.dp))

                // Minimal bold headline matching reference screenshots
                Text(
                    text = buildAnnotatedString {
                        if (isSignUp) {
                            withStyle(SpanStyle(color = VishifyAuthPalette.White)) { append("Join the ") }
                            withStyle(SpanStyle(color = VishifyAuthPalette.MintGreen)) { append("Rhythm") }
                        } else {
                            withStyle(SpanStyle(color = VishifyAuthPalette.White)) { append("Welcome ") }
                            withStyle(SpanStyle(color = VishifyAuthPalette.MintGreen)) { append("Back") }
                        }
                    },
                    fontSize = 36.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.8).sp
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = if (isSignUp) {
                        "Sign up to experience Ugandan sound"
                    } else {
                        "Sign in to continue listening"
                    },
                    color = VishifyAuthPalette.SecondaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal
                )

                Spacer(Modifier.height(if (isSignUp) 26.dp else 32.dp))

                // Full Name (Sign Up only)
                AnimatedVisibility(visible = isSignUp) {
                    Column(modifier = Modifier.padding(bottom = 18.dp)) {
                        AuthFieldLabel("Full Name")
                        Spacer(Modifier.height(8.dp))
                        GlassAuthField(
                            value = fullName,
                            onValueChange = onFullNameChange,
                            placeholder = "e.g. Moses Okello",
                            leadingIcon = Icons.Outlined.PersonOutline,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier.testTag("auth_name_input")
                        )
                    }
                }

                // Email Address
                AuthFieldLabel("Email Address")
                Spacer(Modifier.height(8.dp))
                GlassAuthField(
                    value = email,
                    onValueChange = onEmailChange,
                    placeholder = "name@example.com",
                    leadingIcon = Icons.Outlined.MailOutline,
                    enabled = !isLoading,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.testTag("auth_email_input")
                )

                Spacer(Modifier.height(18.dp))

                // Password
                AuthFieldLabel("Password")
                Spacer(Modifier.height(8.dp))
                GlassAuthField(
                    value = password,
                    onValueChange = onPasswordChange,
                    placeholder = "••••••••••••",
                    leadingIcon = Icons.Outlined.Lock,
                    enabled = !isLoading,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = onTogglePasswordVisible,
                            enabled = !isLoading,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = VishifyAuthPalette.SecondaryText,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (!isLoading) onSubmit() }
                    ),
                    modifier = Modifier.testTag("auth_password_input")
                )

                // Forgot password? (Login screen only)
                if (!isSignUp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onForgotPassword,
                            enabled = !isLoading,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("auth_forgot_password_button")
                        ) {
                            Text(
                                text = "Forgot password?",
                                color = VishifyAuthPalette.SecondaryText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(26.dp))
                }

                // Inline status / error message (only rendered when needed)
                AuthStatusBanner(
                    infoMessage = infoMessage,
                    errorMessage = errorMessage
                )

                if (!isSignUp) {
                    Spacer(Modifier.height(6.dp))
                }

                // Primary Mint Glow pill button
                MintGlowButton(
                    text = if (isSignUp) "Create account" else "Sign in",
                    isLoading = isLoading,
                    glowAlpha = 0.92f,
                    onClick = onSubmit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("email_auth_submit_button")
                )

                Spacer(Modifier.height(24.dp))

                // Divider row: "or continue with"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = VishifyAuthPalette.White.copy(alpha = 0.14f)
                    )
                    Text(
                        text = "or continue with",
                        color = VishifyAuthPalette.SecondaryText,
                        fontSize = 13.sp
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = VishifyAuthPalette.White.copy(alpha = 0.14f)
                    )
                }

                Spacer(Modifier.height(18.dp))

                // Side-by-side glass pills: real Google Sign-In + real Guest Access
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassOptionPill(
                        label = "Google",
                        enabled = !isLoading,
                        onClick = onGoogleSignIn,
                        leadingContent = { GoogleLogoMark(modifier = Modifier.size(18.dp)) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("google_sign_in_button")
                    )
                    GlassOptionPill(
                        label = "Guest",
                        enabled = !isLoading,
                        onClick = onGuestClick,
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Outlined.Headphones,
                                contentDescription = null,
                                tint = VishifyAuthPalette.MintGreen,
                                modifier = Modifier.size(19.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("continue_guest_button")
                    )
                }
            }

            // Footer prompt matching reference images
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSignUp) "Already have an account?" else "New to Vishify UG?",
                    color = VishifyAuthPalette.SecondaryText,
                    fontSize = 13.sp
                )
                TextButton(
                    onClick = onSwitchMode,
                    enabled = !isLoading,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(if (isSignUp) "auth_mode_sign_in" else "auth_mode_sign_up")
                ) {
                    Text(
                        text = if (isSignUp) "Sign in" else "Create account",
                        color = VishifyAuthPalette.MintGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthAmbientBackground() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to VishifyAuthPalette.TopMintWash,
                    0.18f to VishifyAuthPalette.TopTealMid,
                    0.44f to VishifyAuthPalette.Navy,
                    0.78f to VishifyAuthPalette.DarkNavy,
                    1.0f to VishifyAuthPalette.DeepPurple
                )
            )
            .drawBehind {
                // Soft mint glow along upper edge
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            VishifyAuthPalette.MintGreen.copy(alpha = 0.28f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.02f),
                        radius = size.width * 0.9f
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.02f),
                    radius = size.width * 0.9f
                )
                // Soft violet glow at bottom center/right matching screenshots
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            VishifyAuthPalette.Violet.copy(alpha = 0.20f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.55f, size.height * 0.96f),
                        radius = size.width * 0.85f
                    ),
                    center = Offset(size.width * 0.55f, size.height * 0.96f),
                    radius = size.width * 0.85f
                )
            }
    )
}

@Composable
private fun AuthFieldLabel(text: String) {
    Text(
        text = text,
        color = VishifyAuthPalette.White,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium
    )
}

@Composable
private fun GlassAuthField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    enabled: Boolean,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val borderColor = if (isFocused) {
        VishifyAuthPalette.FieldBorderFocused
    } else {
        VishifyAuthPalette.FieldBorder
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(VishifyAuthPalette.FieldFill)
            .border(
                width = if (isFocused) 1.3.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .padding(start = 14.dp, end = if (trailingIcon != null) 2.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = if (isFocused) VishifyAuthPalette.MintGreen else VishifyAuthPalette.SecondaryText,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = VishifyAuthPalette.SecondaryText.copy(alpha = 0.72f),
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(
                    color = VishifyAuthPalette.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal
                ),
                cursorBrush = SolidColor(VishifyAuthPalette.MintGreen),
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isFocused = it.isFocused }
            )
        }
        if (trailingIcon != null) {
            trailingIcon()
        }
    }
}

@Composable
private fun MintGlowButton(
    text: String,
    isLoading: Boolean,
    glowAlpha: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1.0f,
        animationSpec = spring(stiffness = 500f),
        label = "cta_scale"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .height(54.dp)
            .drawBehind {
                drawRoundRect(
                    color = VishifyAuthPalette.BrightMint.copy(alpha = 0.28f * glowAlpha),
                    topLeft = Offset(-4.dp.toPx(), 2.dp.toPx()),
                    size = Size(size.width + 8.dp.toPx(), size.height + 6.dp.toPx()),
                    cornerRadius = CornerRadius(size.height / 2f + 4.dp.toPx())
                )
            }
            .clip(CircleShape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF7AF6CB),
                        VishifyAuthPalette.BrightMint,
                        Color(0xFF1BB78B)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = Color(0x55FFFFFF),
                shape = CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isLoading,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = VishifyAuthPalette.White,
                strokeWidth = 2.4.dp,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Text(
                text = text,
                color = VishifyAuthPalette.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp
            )
        }
    }
}

@Composable
private fun GlassOptionPill(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    leadingContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = VishifyAuthPalette.PillFill,
        border = BorderStroke(1.dp, VishifyAuthPalette.PillBorder),
        modifier = modifier
            .height(50.dp)
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else 0.55f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            leadingContent()
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                color = VishifyAuthPalette.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AuthStatusBanner(
    infoMessage: String?,
    errorMessage: String?
) {
    if (!infoMessage.isNullOrBlank()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(VishifyAuthPalette.DeepTeal.copy(alpha = 0.65f))
                .border(1.dp, VishifyAuthPalette.MintGreen.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = infoMessage,
                color = VishifyAuthPalette.White,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Start
            )
        }
    }

    if (!errorMessage.isNullOrBlank()) {
        val extractedSha1 = remember(errorMessage) {
            Regex("""Current APK SHA-1:\s*([0-9A-Fa-f:]+)""")
                .find(errorMessage)
                ?.groupValues
                ?.getOrNull(1)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ErrorAccent.copy(alpha = 0.14f))
                .border(1.dp, ErrorAccent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = errorMessage,
                color = Color(0xFFFFB4B4),
                style = MaterialTheme.typography.bodySmall
            )
            if (!extractedSha1.isNullOrBlank()) {
                val context = LocalContext.current
                var copied by remember(extractedSha1) { mutableStateOf(false) }
                TextButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Vishify SHA-1", extractedSha1))
                        copied = true
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("auth_copy_sha1_button")
                ) {
                    Text(
                        text = if (copied) "SHA-1 Copied" else "Copy SHA-1 Fingerprint",
                        color = VishifyAuthPalette.MintGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun VishifyNoteMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barBrush = Brush.horizontalGradient(
            listOf(VishifyAuthPalette.MintGreen, VishifyAuthPalette.Teal)
        )
        // Three subtle horizontal sound lines matching the header logo mark
        drawLine(
            brush = barBrush,
            start = Offset(w * 0.08f, h * 0.25f),
            end = Offset(w * 0.44f, h * 0.25f),
            strokeWidth = h * 0.09f,
            cap = StrokeCap.Round
        )
        drawLine(
            brush = barBrush,
            start = Offset(w * 0.08f, h * 0.44f),
            end = Offset(w * 0.38f, h * 0.44f),
            strokeWidth = h * 0.09f,
            cap = StrokeCap.Round
        )
        drawLine(
            brush = barBrush,
            start = Offset(w * 0.14f, h * 0.63f),
            end = Offset(w * 0.32f, h * 0.63f),
            strokeWidth = h * 0.09f,
            cap = StrokeCap.Round
        )
        // Music note stem + flag + circle head
        drawCircle(
            brush = barBrush,
            radius = h * 0.14f,
            center = Offset(w * 0.56f, h * 0.72f)
        )
        drawLine(
            brush = barBrush,
            start = Offset(w * 0.67f, h * 0.71f),
            end = Offset(w * 0.67f, h * 0.20f),
            strokeWidth = h * 0.095f,
            cap = StrokeCap.Round
        )
        drawLine(
            brush = barBrush,
            start = Offset(w * 0.67f, h * 0.20f),
            end = Offset(w * 0.90f, h * 0.30f),
            strokeWidth = h * 0.095f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun GoogleLogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.22f
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val topLeft = Offset(inset, inset)

        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 215f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 135f,
            sweepAngle = 85f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 45f,
            sweepAngle = 95f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -5f,
            sweepAngle = 55f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.50f, size.height * 0.50f),
            end = Offset(size.width - inset * 0.4f, size.height * 0.50f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Butt
        )
    }
}
