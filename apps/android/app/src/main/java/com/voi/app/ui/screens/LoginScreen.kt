package com.voi.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voi.app.BuildConfig
import com.voi.app.R
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.network.GoogleSignInOutcome
import com.voi.app.core.theme.GoogleLogoMark
import com.voi.app.core.theme.LocalVoiColors
import com.voi.app.core.theme.VoiCard
import com.voi.app.core.theme.VoiProminentButton
import com.voi.app.core.theme.VoiRadius
import com.voi.app.core.theme.VoiSpacing
import com.voi.app.core.theme.VoiTintedButton
import com.voi.app.ui.AppViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    appViewModel: AppViewModel,
    onBrowseGuest: () -> Unit
) {
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loadingGoogle by remember { mutableStateOf(false) }
    var loadingDev by remember { mutableStateOf(false) }
    var devEmail by remember { mutableStateOf("minh@voi.dev") }
    var devName by remember { mutableStateOf("Minh Nguyen") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var legalSheetPrivacy by remember { mutableStateOf<Boolean?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VoiSpacing.xl, vertical = VoiSpacing.xl)
            .testTag("login_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 380.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.voi_app_icon),
                contentDescription = "Voi",
                modifier = Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(20.dp))
            )
            Spacer(Modifier.height(VoiSpacing.lg))
            Text(
                text = "Voi",
                style = MaterialTheme.typography.displaySmall,
                color = colors.ink
            )
            Spacer(Modifier.height(VoiSpacing.xs))
            Text(
                text = s.loginTagline,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(32.dp))

            // Primary Google Sign-In button matching iOS LoginView
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(VoiRadius.control))
                    .clickable(enabled = !loadingGoogle && !loadingDev) {
                        loadingGoogle = true
                        scope.launch {
                            when (val res = appViewModel.signInWithGoogle(context)) {
                                is GoogleSignInOutcome.Success -> Unit
                                GoogleSignInOutcome.Cancelled -> Unit
                                is GoogleSignInOutcome.Error -> errorMessage = res.message
                            }
                            loadingGoogle = false
                        }
                    }
                    .testTag("google_signin_btn"),
                shape = RoundedCornerShape(VoiRadius.control),
                color = colors.surface,
                border = BorderStroke(0.5.dp, colors.line)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (loadingGoogle) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.court
                        )
                    } else {
                        GoogleLogoMark()
                    }
                    Spacer(Modifier.width(VoiSpacing.md))
                    Text(
                        text = s.continueWithGoogle,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink
                    )
                }
            }

            Spacer(Modifier.height(VoiSpacing.md))

            VoiTintedButton(
                text = s.browseCommunityGuest,
                onClick = onBrowseGuest,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("guest_browse_btn")
            )

            if (BuildConfig.DEV_LOGIN_ENABLED) {
                Spacer(Modifier.height(VoiSpacing.xl))
                VoiCard {
                    Text(
                        text = s.devSignInTitle,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.muted
                    )
                    Spacer(Modifier.height(VoiSpacing.sm))
                    OutlinedTextField(
                        value = devEmail,
                        onValueChange = { devEmail = it },
                        label = { Text(s.emailLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dev_email_input")
                    )
                    Spacer(Modifier.height(VoiSpacing.sm))
                    OutlinedTextField(
                        value = devName,
                        onValueChange = { devName = it },
                        label = { Text(s.displayNameLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dev_name_input")
                    )
                    Spacer(Modifier.height(VoiSpacing.md))
                    VoiProminentButton(
                        text = s.devSignInButton,
                        loading = loadingDev,
                        enabled = devEmail.contains("@"),
                        onClick = {
                            loadingDev = true
                            scope.launch {
                                appViewModel.signInDev(devEmail, devName)
                                    .onFailure { errorMessage = it.message ?: s.somethingWentWrong }
                                loadingDev = false
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dev_signin_btn")
                    )
                }
            }

            Spacer(Modifier.height(VoiSpacing.xl))

            Text(
                text = s.legalPrefix,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                textAlign = TextAlign.Center
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { legalSheetPrivacy = false }) {
                    Text(s.termsOfUse, color = colors.court, style = MaterialTheme.typography.bodySmall)
                }
                Text("·", color = colors.muted)
                TextButton(onClick = { legalSheetPrivacy = true }) {
                    Text(s.privacyPolicy, color = colors.court, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    if (errorMessage != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text(s.signInFailed) },
            text = { Text(errorMessage.orEmpty()) },
            confirmButton = {
                TextButton(onClick = { errorMessage = null }) { Text(s.ok) }
            }
        )
    }

    legalSheetPrivacy?.let { isPrivacy ->
        ModalBottomSheet(
            onDismissRequest = { legalSheetPrivacy = null },
            containerColor = colors.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = VoiSpacing.lg)
                    .padding(bottom = VoiSpacing.xl)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isPrivacy) s.privacyPolicy else s.termsOfUse,
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.ink
                    )
                    TextButton(onClick = { legalSheetPrivacy = null }) {
                        Text(s.done, color = colors.court)
                    }
                }
                HorizontalDivider(color = colors.line)
                Spacer(Modifier.height(VoiSpacing.md))
                LegalDocumentContent(isPrivacy = isPrivacy)
            }
        }
    }
}
