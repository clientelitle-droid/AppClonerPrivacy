package com.glowteddy.appclonerprivacy

import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Typeface
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("profiles", MODE_PRIVATE) }
    private val bg = Color.rgb(13, 16, 28)
    private val panel = Color.rgb(25, 30, 48)
    private val mint = Color.rgb(91, 230, 190)
    private val apps by lazy {
        packageManager.getInstalledApplications(0)
            .filter { packageManager.getLaunchIntentForPackage(it.packageName) != null && it.packageName != packageName }
            .sortedBy { packageManager.getApplicationLabel(it).toString().lowercase() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 24, 18, 16)
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        content.addView(text("APP CLONER", 25, mint, true))
        content.addView(text("PRIVACY  •  PERFORMANCE", 12, Color.LTGRAY, true))
        content.addView(space(14))
        content.addView(card("Protección DNS", "Filtra dominios conocidos de rastreo mediante una VPN local. Android solicitará permiso antes de activarla."))
        content.addView(space(8))
        val vpnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 10, 12, 10)
            setBackgroundColor(panel)
        }
        vpnRow.addView(text("Filtro DNS activo", 14, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
        val vpnButton = Button(this).apply {
            text = if (DnsFilterService.running) "DETENER" else "ACTIVAR"
            setOnClickListener { if (DnsFilterService.running) stopFilter() else startFilter() }
        }
        vpnRow.addView(vpnButton)
        content.addView(vpnRow)
        content.addView(space(8))
        val domains = prefs.getString("blocked_domains", DnsFilterService.DEFAULT_BLOCKLIST) ?: DnsFilterService.DEFAULT_BLOCKLIST
        val domainRow = Button(this).apply {
            text = "Editar dominios bloqueados"
            setOnClickListener { editDomains() }
        }
        content.addView(domainRow)
        content.addView(Button(this).apply {
            text = "Actualizar lista StevenBlack"
            setOnClickListener { updateStevenBlack() }
        })
        content.addView(Button(this).apply {
            text = "Editar excepciones (lista blanca)"
            setOnClickListener { editAllowedDomains() }
        })
        content.addView(space(12))
        content.addView(card("Perfiles por aplicación", "Activa el perfil DNS en las aplicaciones que quieras proteger. Si no marcas ninguna, el filtro se aplica a todas las aplicaciones compatibles."))
        content.addView(space(8))

        apps.forEach { info ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(10, 8, 8, 8)
                setBackgroundColor(panel)
            }
            row.addView(ImageView(this).apply {
                setImageDrawable(packageManager.getApplicationIcon(info))
                layoutParams = LinearLayout.LayoutParams(38, 38)
            })
            val names = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(9, 0, 3, 0)
            }
            names.addView(text(packageManager.getApplicationLabel(info).toString(), 13, Color.WHITE, true))
            names.addView(text(info.packageName, 9, Color.LTGRAY, false))
            row.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
            val toggle = Switch(this).apply {
                text = "DNS"
                textSize = 10f
                isChecked = prefs.getBoolean("profile_" + info.packageName, false)
                setTextColor(Color.WHITE)
                buttonTintList = android.content.res.ColorStateList.valueOf(mint)
                setOnCheckedChangeListener { _, checked ->
                    prefs.edit().putBoolean("profile_" + info.packageName, checked).apply()
                }
            }
            row.addView(toggle)
            row.setOnClickListener { openApp(info) }
            val lp = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 6 }
            content.addView(row, lp)
        }

        content.addView(space(12))
        content.addView(text("HERRAMIENTAS", 15, mint, true))
        content.addView(Button(this).apply {
            text = "Batería y actividad en segundo plano"
            setOnClickListener { openBatterySettings() }
        })
        content.addView(Button(this).apply {
            text = "Permisos de aplicaciones"
            setOnClickListener { startActivity(Intent(Settings.ACTION_APPLICATION_SETTINGS)) }
        })
        content.addView(Button(this).apply {
            text = "Clonar aplicaciones"
            setOnClickListener {
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle("Clonación aislada")
                    .setMessage("La clonación real con datos separados requiere un perfil de trabajo administrado por Android o una función Dual Apps del fabricante. Una app normal no puede copiar de forma segura los datos privados de otra app. Esta versión todavía no crea el perfil de trabajo.")
                    .setPositiveButton("Entendido", null).show()
            }
        })
        content.addView(space(10))
        content.addView(text("Privacidad: el filtro funciona localmente. No elimina anuncios integrados ni puede bloquear DNS cifrado (DoH/DoT) o conexiones directas por IP. Las opciones de batería y permisos abren los ajustes de Android; no fuerzan cambios.", 11, Color.LTGRAY, false))

        root.addView(text("App Cloner Privacy 1.2.0 • protección DNS", 10, Color.GRAY, false).apply {
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 0)
        })
        setContentView(root)
    }


    private fun editAllowedDomains() {
        val input = EditText(this).apply {
            setText(prefs.getString("allowed_domains", ""))
            hint = "dominio-permitido.com"
            minLines = 4
            gravity = Gravity.TOP
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Dominios permitidos")
            .setMessage("Un dominio por línea. Estas excepciones tienen prioridad sobre las listas de bloqueo.")
            .setView(input)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar") { _, _ ->
                prefs.edit().putString("allowed_domains", input.text.toString()).apply()
                Toast.makeText(this, "Excepciones guardadas", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun updateStevenBlack() {
        Toast.makeText(this, "Descargando lista de protección…", Toast.LENGTH_SHORT).show()
        thread(name = "StevenBlackUpdater") {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 15000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "AppClonerPrivacy/1.2")
                }
                val domains = connection.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.mapNotNull { line ->
                        val clean = line.substringBefore("#").trim()
                        val parts = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
                        if (parts.size >= 2 && (parts[0] == "0.0.0.0" || parts[0] == "127.0.0.1")) {
                            parts.drop(1).filter { it.contains('.') && !it.startsWith("localhost") }
                        } else emptyList()
                    }.flatten().distinct().take(180000).joinToString("\n")
                }
                prefs.edit().putString("stevenblack_domains", domains).putLong("stevenblack_updated", System.currentTimeMillis()).apply()
                runOnUiThread { Toast.makeText(this, "Lista actualizada: ${domains.lineSequence().count()} dominios", Toast.LENGTH_LONG).show() }
            } catch (_: Exception) {
                runOnUiThread { Toast.makeText(this, "No se pudo actualizar. Se conserva la lista anterior.", Toast.LENGTH_LONG).show() }
            } finally { connection?.disconnect() }
        }
    }

    private fun startFilter() {
        val consent = VpnService.prepare(this)
        if (consent != null) startActivityForResult(consent, 41)
        else onActivityResult(41, RESULT_OK, null)
    }

    private fun stopFilter() {
        startService(Intent(this, DnsFilterService::class.java).setAction(DnsFilterService.ACTION_STOP))
        render()
    }

    private fun openApp(info: ApplicationInfo) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.parse("package:" + info.packageName)
        }
        startActivity(intent)
    }

    private fun openBatterySettings() {
        try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun editDomains() {
        val input = EditText(this).apply {
            setText(prefs.getString("blocked_domains", DnsFilterService.DEFAULT_BLOCKLIST))
            hint = "un-dominio-por-línea"
            minLines = 5
            gravity = Gravity.TOP
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Lista DNS de bloqueo")
            .setMessage("Un dominio por línea. También se bloquean sus subdominios.")
            .setView(input)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar") { _, _ ->
                prefs.edit().putString("blocked_domains", input.text.toString()).apply()
                if (DnsFilterService.running) {
                    stopService(Intent(this, DnsFilterService::class.java))
                    startFilter()
                }
            }.show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41) {
            if (resultCode == RESULT_OK) {
                val intent = Intent(this, DnsFilterService::class.java).setAction(DnsFilterService.ACTION_START)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            }
            render()
        }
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
            setPadding(13, 11, 13, 11)
            setBackgroundColor(panel)
            addView(text(title, 14, mint, true))
            addView(text(body, 11, Color.LTGRAY, false))
        }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, height)
    }
}
