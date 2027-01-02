@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.vault

import io.aravind9643.core.ui.components.CorePage
import io.aravind9643.core.ui.components.NoticeCard
import androidx.compose.material.icons.rounded.Info
import io.aravind9643.core.ui.components.CoreTopBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.countOf
import io.aravind9643.core.format.formatFileSize
import io.aravind9643.core.ui.components.ConfirmDialog
import io.aravind9643.core.ui.components.EmptyState
import io.aravind9643.core.ui.components.TextDialog
import kotlinx.coroutines.delay
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.local.UnlockResult
import io.aravind9643.vxplayer.ui.components.VideoCollection

const val MIN_PIN = 4
private const val MAX_PIN = 12

/** [askBiometric] shows the system prompt and calls back on success; null when the device has none. */
@Composable
fun VaultScreen(ui: MainUiState, vm: MainViewModel, askBiometric: ((onSuccess: () -> Unit) -> Unit)?, onBack: () -> Unit) {
    var changingPin by remember { mutableStateOf(false) }
    when {
        !ui.hasVaultPin -> PinSetup("Create a vault PIN", null, onBack) { vm.setVaultPin(it) }
        !ui.isVaultUnlocked -> {
            changingPin = false
            UnlockPage(ui, vm, askBiometric, onBack) { changingPin = true }
        }
        changingPin -> PinSetup("Choose a new PIN", { changingPin = false }, onBack) {
            vm.setVaultPin(it)
            changingPin = false
        }
        else -> VaultContents(ui, vm, askBiometric, { changingPin = true }, onBack)
    }
    ui.recoveryCode?.let { code ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Save your recovery code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("It is the only way in if you forget your PIN. Write it down now: VX Player does not show it again.")
                    SelectionContainer { Text(code, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace) }
                }
            },
            confirmButton = { Button(onClick = vm::recoveryCodeSaved) { Text("I saved it") } },
        )
    }
}

@Composable
private fun VaultContents(
    ui: MainUiState, vm: MainViewModel, askBiometric: ((() -> Unit) -> Unit)?, onChangePin: () -> Unit, onBack: () -> Unit,
) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    var menu by remember { mutableStateOf(false) }
    var newCode by remember { mutableStateOf(false) }
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            CoreTopBar(
                "Vault", scroll, "${countOf(ui.vaultVideos.size, "video")} · ${formatFileSize(ui.vaultVideos.sumOf { it.sizeBytes })}", onBack,
                actions = {
                    IconButton(onClick = vm::lockVault) { Icon(Icons.Rounded.Lock, "Lock vault") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Vault options") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Change PIN") }, {
                                menu = false
                                onChangePin()
                            })
                            DropdownMenuItem({ Text("New recovery code") }, {
                                menu = false
                                newCode = true
                            })
                            if (askBiometric != null) {
                                DropdownMenuItem({ Text("Unlock with biometrics") }, {
                                    menu = false
                                    if (ui.isBiometricEnabled) vm.setBiometric(false) else askBiometric { vm.setBiometric(true) }
                                }, trailingIcon = { if (ui.isBiometricEnabled) Icon(Icons.Rounded.Check, "On") })
                            }
                        }
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Box(Modifier.padding(inner).fillMaxSize()) {
            if (ui.vaultVideos.isEmpty()) {
                EmptyState(Icons.Rounded.Lock, "The vault is empty", "Open a video's options and choose Move to vault.")
            } else {
                VideoCollection(
                    ui.vaultVideos, ui, vm, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    header = {
                        NoticeCard(
                            Icons.Rounded.Info, "Only on this phone",
                            "Uninstalling VX Player or clearing its data deletes the vault. Move videos back out first.",
                            Modifier.padding(bottom = 8.dp),
                        )
                    },
                )
            }
        }
    }
    if (newCode) {
        ConfirmDialog("Make a new recovery code?", "The old code stops working.", "Make new code", { newCode = false }, vm::newRecoveryCode)
    }
}

@Composable
private fun PinSetup(title: String, onCancel: (() -> Unit)?, onBack: () -> Unit, onDone: (String) -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var mismatch by remember { mutableStateOf(false) }
    PinPage(
        onBack = onBack,
        title = if (first == null) title else "Enter it again",
        message = when {
            mismatch -> "The PINs did not match. Start again."
            first == null -> "Use $MIN_PIN to $MAX_PIN digits."
            else -> "This makes sure there was no typo."
        },
        isError = mismatch,
        pin = pin,
        onPin = {
            pin = it
            mismatch = false
        },
        onSubmit = {
            when (first) {
                null -> first = pin
                pin -> onDone(pin)
                else -> {
                    first = null
                    mismatch = true
                }
            }
            pin = ""
        },
    ) { if (onCancel != null) TextButton(onClick = onCancel) { Text("Cancel") } }
}

@Composable
private fun UnlockPage(ui: MainUiState, vm: MainViewModel, askBiometric: ((() -> Unit) -> Unit)?, onBack: () -> Unit, onRecovered: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var lockedUntil by remember { mutableLongStateOf(0L) }
    var secondsLeft by remember { mutableLongStateOf(0L) }
    var recovering by remember { mutableStateOf(false) }
    val biometric = askBiometric.takeIf { ui.isBiometricEnabled }

    LaunchedEffect(Unit) { biometric?.invoke(vm::openVault) }
    LaunchedEffect(lockedUntil) {
        while (true) {
            secondsLeft = ((lockedUntil - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0)
            if (secondsLeft == 0L) break
            delay(500)
        }
    }
    fun handle(result: UnlockResult, noun: String) {
        when (result) {
            UnlockResult.Success -> error = null
            is UnlockResult.Wrong -> error = "Wrong $noun. ${result.attemptsLeft} tries left."
            is UnlockResult.LockedOut -> {
                error = null
                lockedUntil = result.untilMs
            }
        }
    }
    PinPage(
        onBack = onBack,
        title = "Vault locked",
        message = if (secondsLeft > 0) "Too many tries. Wait $secondsLeft seconds." else error ?: "Enter your PIN.",
        isError = error != null || secondsLeft > 0,
        pin = pin,
        enabled = secondsLeft == 0L,
        onPin = {
            pin = it
            error = null
        },
        onSubmit = {
            handle(vm.unlockVault(pin), "PIN")
            pin = ""
        },
        extraKey = biometric?.let {
            { IconButton({ it(vm::openVault) }, Modifier.size(72.dp)) { Icon(Icons.Rounded.Fingerprint, "Use biometrics", Modifier.size(32.dp)) } }
        },
    ) { if (ui.hasRecoveryCode) TextButton(onClick = { recovering = true }) { Text("Forgot PIN") } }
    if (recovering) {
        TextDialog("Use your recovery code", "Recovery code", "Unlock", onDismiss = { recovering = false }) {
            val result = vm.recoverVault(it)
            handle(result, "code")
            if (result == UnlockResult.Success) onRecovered()
        }
    }
}

@Composable
private fun PinPage(
    onBack: () -> Unit,
    title: String,
    message: String,
    isError: Boolean,
    pin: String,
    onPin: (String) -> Unit,
    onSubmit: () -> Unit,
    enabled: Boolean = true,
    extraKey: (@Composable () -> Unit)? = null,
    footer: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    CorePage("", onBack) { inner -> Column(
        Modifier.padding(inner).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) {
            Icon(Icons.Rounded.Lock, null, Modifier.padding(20.dp).size(28.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized)
        Text(
            message, Modifier.padding(top = 4.dp), textAlign = TextAlign.Center,
            color = if (isError) colors.error else colors.onSurfaceVariant,
        )
        Row(
            Modifier.padding(vertical = 20.dp).height(16.dp).semantics { contentDescription = "${pin.length} digits entered" },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            repeat(maxOf(MIN_PIN, pin.length)) {
                Surface(
                    Modifier.size(14.dp), shape = MaterialTheme.shapes.extraLarge,
                    color = if (it < pin.length) colors.primary else colors.surfaceContainerHighest,
                ) {}
            }
        }
        val add = { digit: Int -> if (enabled && pin.length < MAX_PIN) onPin(pin + digit) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in listOf(1..3, 4..6, 7..9)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { row.forEach { DigitKey(it, enabled) { add(it) } } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (pin.isNotEmpty() || extraKey == null) {
                    IconButton({ onPin(pin.dropLast(1)) }, Modifier.size(72.dp), enabled = pin.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Rounded.Backspace, "Delete digit")
                    }
                } else {
                    extraKey()
                }
                DigitKey(0, enabled) { add(0) }
                FilledIconButton(
                    onSubmit, IconButtonDefaults.shapes(), Modifier.size(72.dp), enabled = enabled && pin.length >= MIN_PIN,
                ) { Icon(Icons.Rounded.Check, "Confirm") }
            }
        }
        footer()
    } }
}

@Composable
private fun DigitKey(digit: Int, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick, IconButtonDefaults.shapes(), Modifier.size(72.dp), enabled = enabled,
        colors = IconButtonDefaults.filledTonalIconButtonColors(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface),
    ) {
        Text("$digit", style = MaterialTheme.typography.headlineSmall)
    }
}
