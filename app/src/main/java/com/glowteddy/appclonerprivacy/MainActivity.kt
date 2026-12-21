package com.glowteddy.appclonerprivacy

import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("profiles", MODE_PRIVATE) }
    private val bg = Color.rgb(13, 16, 28)
    private val panel = Color.rgb(25, 30, 48)
    private val mint = Color.rgb(91, 230, 190)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 28, 20, 20)
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        content.addView(text("APP CLONER", 25, mint, true))
        content.addView(text("PRIVACY  •  PERFORMANCE", 12, Color.LTGRAY, true))
        content.addView(space(18))
        content.addView(card("Panel de control", "Gestiona perfiles locales para reducir actividad innecesaria y revisar las aplicaciones instaladas."))
        content.addView(space(10))
        content.addView(card("Privacidad de red", "La app no envía tus datos a servidores. El bloqueo real de anuncios y rastreadores requiere un filtro DNS/VPN; todavía no está activado en esta primera versión."))
        content.addView(space(10))
        content.addView(card("Clonación compatible", "Android no permite duplicar cualquier APK desde una app normal. Para separar cuentas se necesita un perfil de trabajo o una función admitida por el fabricante."))
        content.addView(space(16))
        content.addView(text("APLICACIONES INSTALADAS", 16, Color.WHITE, true))
        content.addView(text("Activa perfiles por aplicación. Los cambios se guardan localmente; no alteran ni parchean el APK original.", 12, Color.LTGRAY, false))
        content.addView(space(8))

        val apps = packageManager.getInstalledApplications(0)
            .filter { packageManager.getLaunchIntentForPackage(it.packageName) != null }
            .sortedBy { packageManager.getApplicationLabel(it).toString().lowercase() }

        apps.forEach { info ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(12, 10, 8, 10)
                setBackgroundColor(panel)
            }
            val icon = ImageView(this).apply {
                setImageDrawable(packageManager.getApplicationIcon(info))
                layoutParams = LinearLayout.LayoutParams(42, 42)
            }
            row.addView(icon)
            val names = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(10, 0, 4, 0)
            }
            names.addView(text(packageManager.getApplicationLabel(info).toString(), 14, Color.WHITE, true))
            names.addView(text(info.packageName, 10, Color.LTGRAY, false))
            row.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
            val key = "profile_" + info.packageName
            val toggle = Switch(this).apply {
                text = "Perfil"
                textSize = 11f
                isChecked = prefs.getBoolean(key, false)
                setTextColor(Color.WHITE)
                buttonTintList = android.content.res.ColorStateList.valueOf(mint)
                setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
            }
            row.addView(toggle)
            row.setOnClickListener {
                val launch = packageManager.getLaunchIntentForPackage(info.packageName)
                if (launch != null) try { startActivity(launch) } catch (_: Exception) { }
            }
            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.bottomMargin = 7
            content.addView(row, lp)
        }
        val footer = TextView(this).apply {
            text = "App Cloner Privacy 1.0.0  •  Configuración guardada solo en este dispositivo"
            textSize = 11f
            setTextColor(Color.GRAY)
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 8)
        }
        root.addView(footer)
        setContentView(root)
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
            setPadding(0, 3, 0, 3)
        }

    private fun card(title: String, body: String): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 12, 14, 12)
            setBackgroundColor(panel)
            addView(text(title, 15, mint, true))
            addView(text(body, 12, Color.LTGRAY, false))
        }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, height)
    }
}
