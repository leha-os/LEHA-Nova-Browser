/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.security

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.leha.nova.NovaApp
import com.leha.nova.R
import com.leha.nova.core.dp
import com.leha.nova.core.themeColor
import java.security.MessageDigest

/** PIN / biometric gate shown when the app starts. */
class LockActivity : AppCompatActivity() {
    private val entered = StringBuilder()
    private lateinit var dots: TextView
    private lateinit var message: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24.dp, 48.dp, 24.dp, 48.dp)
            setBackgroundColor(themeColor(com.google.android.material.R.attr.colorSurface))
        }
        root.addView(TextView(this).apply {
            text = "Nova LEHA"
            textSize = 30f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.nova_primary))
            gravity = Gravity.CENTER
        })
        message = TextView(this).apply {
            text = getString(R.string.enter_pin)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 12.dp, 0, 12.dp)
        }
        root.addView(message)
        dots = TextView(this).apply { textSize = 30f; gravity = Gravity.CENTER; letterSpacing = 0.4f; minHeight = 56.dp }
        root.addView(dots)
        val grid = GridLayout(this).apply { columnCount = 3 }
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "☝", "0", "⌫")
        keys.forEach { k ->
            val b = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = k
                textSize = 24f
                cornerRadius = 40.dp
                setOnClickListener { press(k) }
            }
            grid.addView(b, GridLayout.LayoutParams().apply {
                width = 84.dp; height = 76.dp
                setMargins(8.dp, 8.dp, 8.dp, 8.dp)
            })
        }
        root.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { finishAffinity() }
        })
        if (NovaApp.instance.prefs.biometric) root.post { biometric() }
    }

    private fun press(k: String) {
        when (k) {
            "⌫" -> if (entered.isNotEmpty()) entered.deleteCharAt(entered.length - 1)
            "☝" -> { biometric(); return }
            else -> if (entered.length < 8) entered.append(k)
        }
        dots.text = "●".repeat(entered.length)
        if (entered.length >= 4 && hash(entered.toString()) == NovaApp.instance.prefs.pinHash) unlock()
        else if (entered.length == 8) {
            message.text = getString(R.string.wrong_pin)
            entered.clear(); dots.text = ""
        }
    }

    private fun biometric() {
        val bm = BiometricManager.from(this)
        if (bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) != BiometricManager.BIOMETRIC_SUCCESS) return
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = unlock()
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Nova LEHA")
                .setSubtitle(getString(R.string.unlock_browser))
                .setNegativeButtonText(getString(R.string.use_pin))
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build()
        )
    }

    private fun unlock() {
        unlocked = true
        finish()
    }

    companion object {
        @Volatile var unlocked = false

        fun hash(pin: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            return md.digest("nova-leha:$pin".toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }
}
