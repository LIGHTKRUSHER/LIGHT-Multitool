package com.light.multitool

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LightApp(this)
        }
    }
}

@Composable
fun LightApp(activity: FragmentActivity) {
    val ctx = LocalContext.current.applicationContext
    var themeMode by remember { mutableStateOf(Prefs.str(ctx, "theme_mode", "OLED")) }
    var compact by remember { mutableStateOf(Prefs.bool(ctx, "compact_ui", false)) }
    var demo by remember { mutableStateOf(Prefs.bool(ctx, "demo_mode", false)) }
    var locked by remember { mutableStateOf(Prefs.bool(ctx, "lock_enabled", false)) }
    var stopAt by remember { mutableLongStateOf(0L) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                if (Prefs.bool(ctx, "lock_enabled", false)) stopAt = System.currentTimeMillis()
            } else if (event == Lifecycle.Event.ON_START) {
                if (Prefs.bool(ctx, "lock_enabled", false) && stopAt > 0L) {
                    val timeout = Prefs.int(ctx, "lock_timeout", 0)
                    if (System.currentTimeMillis() - stopAt >= timeout * 1000L) locked = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    LightMultitoolTheme(themeMode) {
        val d = LocalDensity.current
        val factor = if (compact) 0.88f else 1f
        CompositionLocalProvider(LocalDensity provides Density(d.density * factor, d.fontScale * factor)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                if (locked) {
                    LockScreen(activity, onUnlocked = { locked = false })
                } else {
                    MainScaffold(
                        activity = activity,
                        themeMode = themeMode,
                        onTheme = {
                            themeMode = it
                            Prefs.put(ctx, "theme_mode", it)
                        },
                        compact = compact,
                        onCompact = {
                            compact = it
                            Prefs.put(ctx, "compact_ui", it)
                        },
                        demo = demo,
                        onDemo = {
                            demo = it
                            Prefs.put(ctx, "demo_mode", it)
                        },
                        onWipe = {
                            Lock.wipeAll(ctx)
                            themeMode = "OLED"
                            compact = false
                            demo = false
                            locked = false
                            activity.recreate()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun MainScaffold(
    activity: Activity,
    themeMode: String,
    onTheme: (String) -> Unit,
    compact: Boolean,
    onCompact: (Boolean) -> Unit,
    demo: Boolean,
    onDemo: (Boolean) -> Unit,
    onWipe: () -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var deck by rememberSaveable { mutableStateOf(0) }
    var dailyTab by rememberSaveable { mutableStateOf(0) }
    var systemTab by rememberSaveable { mutableStateOf(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                val items = listOf(
                    Triple(R.string.tab_command, Icons.Default.Home, 0),
                    Triple(R.string.tab_system, Icons.Default.Build, 1),
                    Triple(R.string.tab_daily, Icons.Default.Star, 2),
                    Triple(R.string.tab_security, Icons.Default.Lock, 3)
                )
                items.forEach { (label, icon, index) ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(stringResource(label), fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (tab) {
                0 -> CommandCenterScreen(demo = demo, onNavigate = { newTab, newSystemTab, newDeck ->
                    systemTab = newSystemTab
                    deck = newDeck
                    tab = newTab
                })
                1 -> SystemLabScreen(deck = deck, onDeck = { deck = it }, systemTab = systemTab, onSystemTab = { systemTab = it })
                2 -> DailyScreen(dailyTab = dailyTab, onDailyTab = { dailyTab = it })
                3 -> SecurityScreen(
                    activity = activity,
                    themeMode = themeMode,
                    onTheme = onTheme,
                    compact = compact,
                    onCompact = onCompact,
                    demo = demo,
                    onDemo = onDemo,
                    onWipe = onWipe
                )
            }
        }
    }
}

@Composable
fun LockScreen(activity: FragmentActivity, onUnlocked: () -> Unit) {
    val ctx = LocalContext.current
    val secure = remember { Prefs.bool(ctx, "secure_lock", true) }
    DisposableEffect(secure) {
        val w = activity.window
        if (secure) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val biometricEnabled = remember { Prefs.bool(ctx, "biometric", false) }
    val canBio = remember { Lock.canBiometric(ctx) }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
            if (error.isNotBlank()) {
                Text(error, color = MaterialTheme.colorScheme.error)
            }
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter { ch -> ch.isDigit() }.take(12) },
                label = { Text(stringResource(R.string.sec_pin)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
            )
            ActionBtn(stringResource(R.string.sec_unlock), primary = true, modifier = Modifier.fillMaxWidth()) {
                when (Lock.verify(ctx, pin)) {
                    "ok" -> onUnlocked()
                    "duress" -> {
                        Lock.wipeAll(ctx)
                        activity.recreate()
                    }
                    else -> {
                        error = ctx.getString(R.string.sec_wrong_pin)
                        pin = ""
                    }
                }
            }
            if (biometricEnabled && canBio) {
                ActionBtn(stringResource(R.string.sec_biometric_unlock), modifier = Modifier.fillMaxWidth()) {
                    promptBiometric(activity, onUnlocked)
                }
            }
        }
    }
}

private fun promptBiometric(activity: FragmentActivity, onSuccess: () -> Unit) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(activity.getString(R.string.sec_biometric_title))
        .setNegativeButtonText(activity.getString(R.string.sec_use_pin))
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        .build()
    prompt.authenticate(info)
}
