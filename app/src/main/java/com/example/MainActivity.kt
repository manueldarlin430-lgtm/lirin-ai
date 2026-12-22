package com.example

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * LIRIN AI v1.2 - chat en linea en espanol, gratis y sin clave secreta.
 * Cadena IA: 1) LLM7 anonimo (modelo default) 2) Pollinations text
 * (openai-fast) 3) LLM7 anonimo (modelo fast). Si uno falla, sigue
 * el siguiente. Busqueda: DuckDuckGo Instant Answer y Wikipedia
 * (es/en), siempre mostrando la fuente. El modo local es solo un
 * aviso cuando no hay internet; no es la funcion principal.
 * Sin Firebase/Auth/Gemini al abrir: nada puede tumbar el arranque.
 */
class MainActivity : Activity() {
    private lateinit var mensajes: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var entrada: EditText
    private lateinit var estado: TextView
    private lateinit var btnEnviar: Button
    private lateinit var btnBuscar: Button
    private lateinit var btnProbar: Button
    private val ejecutor = Executors.newSingleThreadExecutor()
    private val historial = mutableListOf<Pair<String, String>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            mostrarPantallaPrincipal()
        } catch (e: Throwable) {
            val aviso = TextView(this)
            aviso.text = "LIRIN AI v1.2\n\nLa app abrio, pero hubo un problema al dibujar la pantalla. Cierra y vuelve a abrirla."
            aviso.textSize = 18f
            aviso.setPadding(48, 48, 48, 48)
            setContentView(aviso)
        }
    }

    private fun fondo(color: Int, radio: Float): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.cornerRadius = radio
        return d
    }

    private fun mostrarPantallaPrincipal() {
        val raiz = LinearLayout(this)
        raiz.orientation = LinearLayout.VERTICAL
        raiz.setBackgroundColor(Color.parseColor("#F4F6FB"))

        val encabezado = LinearLayout(this)
        encabezado.orientation = LinearLayout.VERTICAL
        encabezado.setPadding(48, 44, 48, 30)
        encabezado.background = fondo(Color.parseColor("#172554"), 0f)
        val titulo = TextView(this)
        titulo.text = "LIRIN AI  v1.2"
        titulo.textSize = 28f
        titulo.setTextColor(Color.WHITE)
        titulo.setTypeface(null, Typeface.BOLD)
        encabezado.addView(titulo)
        estado = TextView(this)
        estado.text = if (hayInternet()) "En linea: IA gratis + busqueda en internet (sin clave)"
            else "Sin internet: conecta Wi-Fi o datos para usar la IA en linea"
        estado.textSize = 15f
        estado.setTextColor(Color.parseColor("#BFDBFE"))
        encabezado.addView(estado)
        raiz.addView(encabezado)

        scroll = ScrollView(this)
        mensajes = LinearLayout(this)
        mensajes.orientation = LinearLayout.VERTICAL
        mensajes.setPadding(36, 30, 36, 30)
        scroll.addView(mensajes)
        raiz.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val filaBotones = LinearLayout(this)
        filaBotones.orientation = LinearLayout.HORIZONTAL
        filaBotones.setPadding(30, 8, 30, 0)
        btnProbar = botonSecundario("Probar conexion")
        btnProbar.setOnClickListener { probarConexion() }
        filaBotones.addView(btnProbar, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        btnBuscar = botonSecundario("Buscar en internet")
        btnBuscar.setOnClickListener {
            val q = entrada.text.toString().trim()
            if (q.isEmpty()) {
                agregarMensaje("LIRIN", "Escribe que quieres buscar y toca Buscar en internet.", false)
            } else {
                entrada.setText("")
                agregarMensaje("Tu", q, true)
                buscar(q)
            }
        }
        filaBotones.addView(btnBuscar, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        raiz.addView(filaBotones)

        val fila = LinearLayout(this)
        fila.orientation = LinearLayout.HORIZONTAL
        fila.setPadding(30, 16, 30, 34)
        entrada = EditText(this)
        entrada.hint = "Pregunta en espanol..."
        entrada.textSize = 17f
        entrada.setPadding(34, 24, 34, 24)
        entrada.background = fondo(Color.WHITE, 28f)
        fila.addView(entrada, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        btnEnviar = Button(this)
        btnEnviar.text = "Enviar"
        btnEnviar.textSize = 16f
        btnEnviar.setTextColor(Color.WHITE)
        btnEnviar.background = fondo(Color.parseColor("#2563EB"), 28f)
        btnEnviar.setOnClickListener { enviar() }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.leftMargin = 18
        fila.addView(btnEnviar, lp)
        raiz.addView(fila)
        setContentView(raiz)

        agregarMensaje("LIRIN",
            "Hola, Daniel. Soy LIRIN AI v1.2 y ya trabajo en linea: " +
            "pregunta lo que quieras en espanol y respondo desde servidores " +
            "de IA gratis (LLM7 y Pollinations, sin clave). Con Buscar en " +
            "internet consulto DuckDuckGo y Wikipedia y te muestro la fuente. " +
            "Toca Probar conexion para ver la prueba en vivo.", false)
    }

    private fun botonSecundario(texto: String): Button {
        val b = Button(this)
        b.text = texto
        b.textSize = 14f
        b.setTextColor(Color.parseColor("#1E3A8A"))
        b.background = fondo(Color.parseColor("#DBEAFE"), 24f)
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp.leftMargin = 6
        lp.rightMargin = 6
        b.layoutParams = lp
        return b
    }

    private fun agregarMensaje(autor: String, texto: String, esUsuario: Boolean) {
        val burbuja = TextView(this)
        burbuja.text = autor + "\n" + texto
        burbuja.textSize = 16f
        burbuja.setPadding(36, 26, 36, 26)
        burbuja.setTextColor(if (esUsuario) Color.WHITE else Color.parseColor("#111827"))
        burbuja.background = fondo(
            if (esUsuario) Color.parseColor("#2563EB") else Color.WHITE, 30f)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.gravity = if (esUsuario) Gravity.END else Gravity.START
        lp.topMargin = 12
        lp.bottomMargin = 12
        burbuja.layoutParams = lp
        mensajes.addView(burbuja)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun ocupado(si: Boolean, textoEstado: String) {
        btnEnviar.isEnabled = !si
        btnBuscar.isEnabled = !si
        btnProbar.isEnabled = !si
        estado.text = textoEstado
    }

    private fun hayInternet(): Boolean {
        return try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val red = cm.activeNetworkInfo
            red != null && red.isConnected
        } catch (e: Throwable) {
            true
        }
    }

    private fun avisoSinInternet() {
        ocupado(false, "Sin internet")
        agregarMensaje("LIRIN",
            "No hay internet ahora mismo. LIRIN AI v1.2 trabaja en linea: " +
            "conecta Wi-Fi o datos moviles y vuelve a preguntar. " +
            "Este aviso local es solo eso, un aviso; la IA y la busqueda " +
            "estan en los servidores gratis.", false)
    }

    private fun enviar() {
        val pregunta = entrada.text.toString().trim()
        if (pregunta.isEmpty()) return
        entrada.setText("")
        agregarMensaje("Tu", pregunta, true)
        if (!hayInternet()) {
            avisoSinInternet()
            return
        }
        ocupado(true, "Consultando servidores de IA gratis...")
        ejecutor.execute {
            val intentos = StringBuilder()
            try {
                val r = preguntarIA(pregunta, intentos)
                historial.add(Pair("user", pregunta))
                historial.add(Pair("assistant", r.first))
                while (historial.size > 12) historial.removeAt(0)
                runOnUiThread {
                    ocupado(false, "En linea - respondio " + r.second)
                    agregarMensaje("LIRIN (" + r.second + ")", r.first, false)
                }
            } catch (e: Throwable) {
                // Respaldo final: buscar en internet y mostrar la fuente.
                try {
                    val s = buscarInternet(pregunta, intentos)
                    runOnUiThread {
                        ocupado(false, "IA ocupada - respuesta de busqueda")
                        agregarMensaje("LIRIN (busqueda)",
                            "Los servidores de IA estan ocupados en este momento, " +
                            "asi que busque en internet:\n\n" + s, false)
                    }
                } catch (e2: Throwable) {
                    runOnUiThread {
                        ocupado(false, "Servidores ocupados, intenta de nuevo")
                        agregarMensaje("LIRIN",
                            "No pude conectar con los servidores gratis en este " +
                            "momento (pueden estar saturados). Espera unos " +
                            "segundos y pregunta otra vez.\n\nIntentos:\n" +
                            intentos.toString(), false)
                    }
                }
            }
        }
    }

    private fun buscar(consulta: String) {
        if (!hayInternet()) {
            avisoSinInternet()
            return
        }
        ocupado(true, "Buscando en DuckDuckGo y Wikipedia...")
        ejecutor.execute {
            val intentos = StringBuilder()
            try {
                val s = buscarInternet(consulta, intentos)
                runOnUiThread {
                    ocupado(false, "En linea - busqueda lista")
                    agregarMensaje("LIRIN (internet)", s, false)
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    ocupado(false, "Busqueda sin resultados")
                    agregarMensaje("LIRIN",
                        "No encontre una respuesta directa para eso en " +
                        "DuckDuckGo ni Wikipedia. Prueba con otras palabras " +
                        "o preguntame con Enviar.\n\nIntentos:\n" +
                        intentos.toString(), false)
                }
            }
        }
    }

    private fun probarConexion() {
        if (!hayInternet()) {
            avisoSinInternet()
            return
        }
        ocupado(true, "Probando servidores gratis...")
        agregarMensaje("Tu", "Probar conexion", true)
        ejecutor.execute {
            val intentos = StringBuilder()
            val informe = StringBuilder()
            informe.append("PRUEBA EN VIVO LIRIN AI v1.2\n")
            informe.append("Pregunta IA: Cual es la capital de Republica " +
                "Dominicana? Responde en espanol en una frase.\n")
            try {
                val r = preguntarIA(
                    "Cual es la capital de Republica Dominicana? " +
                    "Responde en espanol en una frase.", intentos)
                informe.append("IA OK - respondio " + r.second + ": \"" +
                    r.first.take(300) + "\"\n")
            } catch (e: Throwable) {
                informe.append("IA: ningun servidor respondio en esta prueba.\n")
            }
            informe.append("Busqueda: Santo Domingo\n")
            try {
                val s = buscarInternet("Santo Domingo", intentos)
                informe.append("Busqueda OK: " + s.take(500) + "\n")
            } catch (e: Throwable) {
                informe.append("Busqueda: sin respuesta en esta prueba.\n")
            }
            informe.append("\nServidores probados en orden:\n")
            informe.append(intentos.toString())
            val texto = informe.toString()
            runOnUiThread {
                ocupado(false, "En linea - prueba terminada")
                agregarMensaje("LIRIN (prueba)", texto, false)
            }
        }
    }

    // ---------- Cadena de IA gratis sin clave secreta ----------

    private fun preguntarIA(pregunta: String, intentos: StringBuilder): Pair<String, String> {
        val errores = mutableListOf<String>()
        try {
            val t = llm7("default", pregunta)
            intentos.append("- LLM7 (default): OK\n")
            return Pair(t, "LLM7")
        } catch (e: Throwable) {
            intentos.append("- LLM7 (default): " + mensajeError(e) + "\n")
            errores.add("LLM7")
        }
        try {
            val t = pollinations(pregunta)
            intentos.append("- Pollinations (openai-fast): OK\n")
            return Pair(t, "Pollinations")
        } catch (e: Throwable) {
            intentos.append("- Pollinations (openai-fast): " + mensajeError(e) + "\n")
            errores.add("Pollinations")
        }
        try {
            val t = llm7("fast", pregunta)
            intentos.append("- LLM7 (fast): OK\n")
            return Pair(t, "LLM7 fast")
        } catch (e: Throwable) {
            intentos.append("- LLM7 (fast): " + mensajeError(e) + "\n")
            errores.add("LLM7 fast")
        }
        throw Exception("Sin respuesta de IA: " + errores.joinToString(", "))
    }

    private fun sistema(): String {
        return "Eres LIRIN AI, un asistente amable creado para Daniel. " +
            "Responde siempre en espanol claro y util. Si no sabes algo " +
            "actual, dilo con honestidad."
    }

    private fun llm7(modelo: String, pregunta: String): String {
        // LLM7 permite uso anonimo gratuito con el token publico "unused";
        // no es una clave secreta ni de pago.
        val mensajesJson = JSONArray()
        mensajesJson.put(JSONObject().put("role", "system").put("content", sistema()))
        for (h in historial) {
            mensajesJson.put(JSONObject().put("role", h.first)
                .put("content", h.second.take(1200)))
        }
        mensajesJson.put(JSONObject().put("role", "user").put("content", pregunta))
        val cuerpo = JSONObject()
            .put("model", modelo)
            .put("messages", mensajesJson)
            .toString()
        val respuesta = httpPost("https://api.llm7.io/v1/chat/completions",
            cuerpo, "Bearer unused")
        val json = JSONObject(respuesta)
        val choices = json.optJSONArray("choices")
            ?: throw Exception("respuesta sin choices")
        if (choices.length() == 0) throw Exception("respuesta vacia")
        val texto = choices.getJSONObject(0).optJSONObject("message")
            ?.optString("content", "")?.trim() ?: ""
        if (texto.length < 2) throw Exception("respuesta vacia")
        return texto
    }

    private fun pollinations(pregunta: String): String {
        val contexto = StringBuilder()
        contexto.append(sistema()).append("\n")
        for (h in historial.takeLast(6)) {
            contexto.append(if (h.first == "user") "Usuario: " else "LIRIN: ")
                .append(h.second.take(500)).append("\n")
        }
        contexto.append("Usuario: ").append(pregunta)
        val codificado = URLEncoder.encode(contexto.toString().take(3000), "UTF-8")
            .replace("+", "%20").replace("*", "%2A")
        val url = "https://text.pollinations.ai/" + codificado +
            "?model=openai-fast&referrer=lirin-ai"
        val texto = httpGet(url).trim()
        val bajo = texto.lowercase()
        if (texto.length < 2 || bajo.startsWith("<!doctype") ||
            bajo.startsWith("<html") || bajo.contains("free limit") ||
            bajo.contains("\"error\"") || bajo.contains("rate limit")) {
            throw Exception("respuesta no valida o limite alcanzado")
        }
        return texto
    }

    // ---------- Busqueda gratuita con fuente ----------

    private fun buscarInternet(consulta: String, intentos: StringBuilder): String {
        try {
            val s = duckDuckGo(consulta)
            intentos.append("- DuckDuckGo Instant Answer: OK\n")
            return s
        } catch (e: Throwable) {
            intentos.append("- DuckDuckGo Instant Answer: " + mensajeError(e) + "\n")
        }
        try {
            val s = wikipedia("es", consulta)
            intentos.append("- Wikipedia en espanol: OK\n")
            return s
        } catch (e: Throwable) {
            intentos.append("- Wikipedia en espanol: " + mensajeError(e) + "\n")
        }
        val s = wikipedia("en", consulta)
        intentos.append("- Wikipedia en ingles: OK\n")
        return s
    }

    private fun duckDuckGo(consulta: String): String {
        val q = URLEncoder.encode(consulta, "UTF-8")
        val url = "https://api.duckduckgo.com/?q=" + q +
            "&format=json&no_html=1&skip_disambig=1"
        val json = JSONObject(httpGet(url))
        val resumen = json.optString("AbstractText", "").trim()
        if (resumen.isNotEmpty()) {
            val fuente = json.optString("AbstractSource", "DuckDuckGo")
            val enlace = json.optString("AbstractURL", "")
            return resumen + "\n\nFuente: " + fuente +
                (if (enlace.isNotEmpty()) " - " + enlace else "") +
                " (via DuckDuckGo)"
        }
        val respuesta = json.optString("Answer", "").trim()
        if (respuesta.isNotEmpty()) {
            return respuesta + "\n\nFuente: DuckDuckGo Instant Answer"
        }
        val definicion = json.optString("Definition", "").trim()
        if (definicion.isNotEmpty()) {
            val enlace = json.optString("DefinitionURL", "")
            return definicion + "\n\nFuente: " +
                json.optString("DefinitionSource", "DuckDuckGo") +
                (if (enlace.isNotEmpty()) " - " + enlace else "")
        }
        val temas = json.optJSONArray("RelatedTopics")
        if (temas != null) {
            for (i in 0 until temas.length()) {
                val tema = temas.optJSONObject(i) ?: continue
                val texto = tema.optString("Text", "").trim()
                if (texto.isNotEmpty()) {
                    val enlace = tema.optString("FirstURL", "")
                    return texto + "\n\nFuente: DuckDuckGo" +
                        (if (enlace.isNotEmpty()) " - " + enlace else "")
                }
            }
        }
        throw Exception("sin respuesta directa")
    }

    private fun wikipedia(idioma: String, consulta: String): String {
        val q = URLEncoder.encode(consulta, "UTF-8")
        val url = "https://" + idioma + ".wikipedia.org/w/api.php" +
            "?action=query&format=json&generator=search&gsrsearch=" + q +
            "&gsrlimit=1&prop=extracts%7Cinfo&exintro=1&explaintext=1&inprop=url"
        val json = JSONObject(httpGet(url))
        val paginas = json.optJSONObject("query")?.optJSONObject("pages")
            ?: throw Exception("sin resultados")
        val claves = paginas.keys()
        if (!claves.hasNext()) throw Exception("sin resultados")
        val pagina = paginas.getJSONObject(claves.next())
        val titulo = pagina.optString("title", "Wikipedia")
        val extracto = pagina.optString("extract", "").trim()
        val enlace = pagina.optString("fullurl", "")
        if (extracto.isEmpty()) throw Exception("sin extracto")
        return titulo + "\n\n" + extracto.take(1500) +
            "\n\nFuente: Wikipedia (" + idioma + ")" +
            (if (enlace.isNotEmpty()) " - " + enlace else "")
    }

    // ---------- HTTP simple, sin librerias ----------

    private fun mensajeError(e: Throwable): String {
        val m = e.message ?: e.javaClass.simpleName
        return m.take(140)
    }

    private fun leerRespuesta(conexion: HttpURLConnection): String {
        val codigo = conexion.responseCode
        val flujo = if (codigo in 200..299) conexion.inputStream
            else conexion.errorStream
        val texto = if (flujo == null) "" else {
            val lector = BufferedReader(InputStreamReader(flujo, "UTF-8"))
            val sb = StringBuilder()
            var linea = lector.readLine()
            while (linea != null) {
                sb.append(linea).append("\n")
                linea = lector.readLine()
            }
            lector.close()
            sb.toString()
        }
        if (codigo !in 200..299) {
            throw Exception("HTTP " + codigo + " " + texto.take(120).replace("\n", " "))
        }
        return texto
    }

    private fun preparar(url: String): HttpURLConnection {
        val conexion = URL(url).openConnection() as HttpURLConnection
        conexion.connectTimeout = 20000
        conexion.readTimeout = 60000
        conexion.setRequestProperty("User-Agent",
            "LIRIN-AI/1.2 (Android; app gratuita de Daniel; github.com/manueldarlin430-lgtm/lirin-ai)")
        conexion.setRequestProperty("Accept", "application/json, text/plain")
        return conexion
    }

    private fun httpGet(url: String): String {
        val conexion = preparar(url)
        conexion.requestMethod = "GET"
        try {
            return leerRespuesta(conexion)
        } finally {
            conexion.disconnect()
        }
    }

    private fun httpPost(url: String, cuerpo: String, autorizacion: String): String {
        val conexion = preparar(url)
        conexion.requestMethod = "POST"
        conexion.doOutput = true
        conexion.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conexion.setRequestProperty("Authorization", autorizacion)
        try {
            val escritor = OutputStreamWriter(conexion.outputStream, "UTF-8")
            escritor.write(cuerpo)
            escritor.flush()
            escritor.close()
            return leerRespuesta(conexion)
        } finally {
            conexion.disconnect()
        }
    }
}
