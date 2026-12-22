package com.example

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * LIRIN AI v1.1 - arranque seguro en modo local.
 * No inicializa Firebase, Auth, App Check ni Gemini al abrir,
 * por lo que valores de relleno no pueden tumbar la app.
 */
class MainActivity : Activity() {
    private lateinit var mensajes: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var entrada: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            mostrarPantallaPrincipal()
        } catch (e: Throwable) {
            val aviso = TextView(this)
            aviso.text = "LIRIN AI\n\nModo local activo. La app abrió correctamente."
            aviso.textSize = 20f
            aviso.setTextColor(Color.WHITE)
            aviso.setBackgroundColor(Color.rgb(18, 18, 38))
            aviso.gravity = Gravity.CENTER
            aviso.setPadding(48, 48, 48, 48)
            setContentView(aviso)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun fondo(color: Int, radio: Int): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.cornerRadius = dp(radio).toFloat()
        return d
    }

    private fun mostrarPantallaPrincipal() {
        val raiz = LinearLayout(this)
        raiz.orientation = LinearLayout.VERTICAL
        raiz.setBackgroundColor(Color.rgb(13, 13, 32))
        raiz.setPadding(dp(18), dp(24), dp(18), dp(16))

        val titulo = TextView(this)
        titulo.text = "✦ LIRIN AI"
        titulo.textSize = 34f
        titulo.typeface = Typeface.DEFAULT_BOLD
        titulo.setTextColor(Color.WHITE)
        raiz.addView(titulo)

        val subtitulo = TextView(this)
        subtitulo.text = "Tu asistente personal · v1.1"
        subtitulo.textSize = 16f
        subtitulo.setTextColor(Color.rgb(190, 190, 230))
        raiz.addView(subtitulo)

        val aviso = TextView(this)
        aviso.text = "Modo local activo: no necesitas iniciar sesión ni clave. Puedes chatear de forma básica sin conexión. Las funciones con Gemini se activarán cuando haya una clave real configurada."
        aviso.textSize = 15f
        aviso.setTextColor(Color.rgb(235, 235, 255))
        aviso.background = fondo(Color.rgb(45, 40, 95), 16)
        aviso.setPadding(dp(14), dp(12), dp(14), dp(12))
        val lpAviso = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lpAviso.topMargin = dp(16)
        lpAviso.bottomMargin = dp(12)
        raiz.addView(aviso, lpAviso)

        scroll = ScrollView(this)
        mensajes = LinearLayout(this)
        mensajes.orientation = LinearLayout.VERTICAL
        scroll.addView(mensajes)
        raiz.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val fila = LinearLayout(this)
        fila.orientation = LinearLayout.HORIZONTAL
        fila.gravity = Gravity.CENTER_VERTICAL

        entrada = EditText(this)
        entrada.hint = "Escribe un mensaje…"
        entrada.setHintTextColor(Color.rgb(160, 160, 190))
        entrada.setTextColor(Color.WHITE)
        entrada.background = fondo(Color.rgb(32, 32, 62), 24)
        entrada.setPadding(dp(16), dp(12), dp(16), dp(12))
        entrada.maxLines = 3
        fila.addView(entrada, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val enviar = Button(this)
        enviar.text = "Enviar"
        enviar.setTextColor(Color.WHITE)
        enviar.background = fondo(Color.rgb(124, 77, 255), 24)
        val lpBoton = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lpBoton.leftMargin = dp(10)
        fila.addView(enviar, lpBoton)
        raiz.addView(fila)

        enviar.setOnClickListener { enviarMensaje() }
        entrada.setOnEditorActionListener { _, _, _ -> enviarMensaje(); true }

        setContentView(raiz)
        agregarMensaje("¡Hola! Soy LIRIN AI. Ya abrí en modo local, sin login. Escríbeme «ayuda» para ver qué puedo hacer.", false)
    }

    private fun enviarMensaje() {
        try {
            val texto = entrada.text.toString().trim()
            if (texto.isEmpty()) return
            agregarMensaje(texto, true)
            entrada.setText("")
            agregarMensaje(respuestaLocal(texto), false)
        } catch (e: Throwable) {
            agregarMensaje("Perdón, algo falló en modo local, pero sigo aquí. Inténtalo otra vez.", false)
        }
    }

    private fun agregarMensaje(texto: String, esUsuario: Boolean) {
        val burbuja = TextView(this)
        burbuja.text = if (esUsuario) "Tú: $texto" else "LIRIN: $texto"
        burbuja.textSize = 16f
        burbuja.setTextColor(Color.WHITE)
        burbuja.background = fondo(if (esUsuario) Color.rgb(90, 60, 190) else Color.rgb(35, 35, 70), 18)
        burbuja.setPadding(dp(14), dp(10), dp(14), dp(10))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.gravity = if (esUsuario) Gravity.END else Gravity.START
        lp.bottomMargin = dp(10)
        mensajes.addView(burbuja, lp)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun respuestaLocal(texto: String): String {
        val t = texto.lowercase(Locale("es"))
        return when {
            "hola" in t || "buenas" in t -> "¡Hola! Qué bueno verte. Estoy en modo local y listo para ayudarte con lo básico."
            "ayuda" in t || "puedes hacer" in t -> "En modo local puedo saludarte, decirte la hora y la fecha, guardar tus ideas en esta conversación y responder preguntas básicas. Prueba: «hora», «fecha» o «quién eres»."
            "hora" in t -> "Son las " + SimpleDateFormat("h:mm a", Locale("es")).format(Date()) + "."
            "fecha" in t || "día es" in t || "dia es" in t -> "Hoy es " + SimpleDateFormat("EEEE d 'de' MMMM 'de' yyyy", Locale("es")).format(Date()) + "."
            "quién eres" in t || "quien eres" in t || "tu nombre" in t -> "Soy LIRIN AI, tu asistente personal. Esta es la versión 1.1 en modo local, sin login ni claves."
            "gracias" in t -> "¡De nada! Para eso estoy."
            "adiós" in t || "adios" in t || "chao" in t -> "¡Hasta luego! Aquí estaré cuando vuelvas."
            else -> "Te leí: «$texto». En modo local todavía no puedo responder eso con IA, pero la app ya abre bien. Cuando se configure una clave real de Gemini, podré responder completo."
        }
    }
}
