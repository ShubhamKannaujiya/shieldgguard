package com.example.shieldguard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.shieldguard.ui.navigation.AppNavigation
import com.example.shieldguard.ui.theme.ShieldGuardTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as ShieldGuardApp).container
        setContent {
            ShieldGuardTheme {
                AppNavigation(container)
            }
        }
    }
}
