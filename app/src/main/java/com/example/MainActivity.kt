package com.example

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * LIRIN AI v1.2 en linea, gratis y sin clave secreta.
 * Chat IA: Pollinations (openai) -> LLM7 anonimo (fast) -> LLM7
 * (default) -> Duck.ai; si todos estan en limite, espera y reintenta
 * Pollinations. Imagen: Pollinations image -> gen.pollinations.ai.
 * Video: storyboard animado de 3 escenas (no hay conector de video
 * gratis sin clave activo; la app lo dice con la verdad). Las claves
 * y conectores internos de Muse no se pueden compartir.
 * Busqueda: DuckDuckGo y Wikipedia con fuente. Local solo es aviso.
 */
class MainActivity : Activity() {
    private lateinit var mensajes: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var entrada: EditText
    private lateinit var estado: TextView
    private val botones = mutableListOf<Button>()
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
        estado.text = if (hayInternet()) "En linea: IA + imagenes + busqueda, gratis sin clave"
            else "Sin internet: conecta Wi-Fi o datos para usar LIRIN en linea"
        estado.textSize = 15f
        estado.setTextColor(Color.parseColor("#BFDBFE"))
        encabezado.addView(estado)
        raiz.addView(encabezado)
        scroll = ScrollView(this)
        mensajes = LinearLayout(this)
        mensajes.orientation = LinearLayout.VERTICAL
        mensajes.setPadding(36, 30, 36, 30)
        scroll.addView(mensajes)
        raiz.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val fila1 = LinearLayout(this)
        fila1.orientation = LinearLayout.HORIZONTAL
        fila1.setPadding(30, 8, 30, 0)
        fila1.addView(botonSecundario("Probar conexion") { probarConexion() })
        fila1.addView(botonSecundario("Buscar en internet") { accionTexto { buscar(it) } })
        raiz.addView(fila1)
        val fila2 = LinearLayout(this)
        fila2.orientation = LinearLayout.HORIZONTAL
        fila2.setPadding(30, 8, 30, 0)
        fila2.addView(botonSecundario("Crear imagen") { accionTexto { crearImagen(it) } })
        fila2.addView(botonSecundario("Video storyboard") { accionTexto { storyboard(it) } })
        raiz.addView(fila2)
        val fila = LinearLayout(this)
        fila.orientation = LinearLayout.HORIZONTAL
        fila.setPadding(30, 16, 30, 34)
        entrada = EditText(this)
        entrada.hint = "Pregunta o describe una imagen..."
        entrada.textSize = 17f
        entrada.setPadding(34, 24, 34, 24)
        entrada.background = fondo(Color.WHITE, 28f)
        fila.addView(entrada, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val btnEnviar = Button(this)
        btnEnviar.text = "Enviar"
        btnEnviar.textSize = 16f
        btnEnviar.setTextColor(Color.WHITE)
        btnEnviar.background = fondo(Color.parseColor("#2563EB"), 28f)
        btnEnviar.setOnClickListener { enviar() }
        botones.add(btnEnviar)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.leftMargin = 18
        fila.addView(btnEnviar, lp)
        raiz.addView(fila)
        setContentView(raiz)
        agregarMensaje("LIRIN", "Hola, Daniel. Soy LIRIN AI v1.2 y trabajo en linea, gratis y sin clave: chat con Pollinations, LLM7 y Duck.ai en cadena; imagenes con Pollinations; busqueda con DuckDuckGo y Wikipedia mostrando la fuente. Video: te hago un storyboard animado de 3 escenas, porque no hay conector de video gratis sin clave activo (las claves internas de Muse no se pueden compartir). Toca Probar conexion para ver la prueba en vivo.", false)
    }

    private fun botonSecundario(texto: String, accion: () -> Unit): Button {
        val b = Button(this)
        b.text = texto
        b.textSize = 14f
        b.setTextColor(Color.parseColor("#1E3A8A"))
        b.background = fondo(Color.parseColor("#DBEAFE"), 24f)
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp.leftMargin = 6
        lp.rightMargin = 6
        b.layoutParams = lp
        b.setOnClickListener { accion() }
        botones.add(b)
        return b
    }

    private fun accionTexto(accion: (String) -> Unit) {
        val q = entrada.text.toString().trim()
        if (q.isEmpty()) {
            agregarMensaje("LIRIN", "Escribe primero tu pregunta o la descripcion de la imagen.", false)
        } else {
            entrada.setText("")
            agregarMensaje("Tu", q, true)
            accion(q)
        }
    }

    private fun agregarMensaje(autor: String, texto: String, esUsuario: Boolean) {
        val burbuja = TextView(this)
        burbuja.text = autor + "\n" + texto
        burbuja.textSize = 16f
        burbuja.setPadding(36, 26, 36, 26)
        burbuja.setTextColor(if (esUsuario) Color.WHITE else Color.parseColor("#111827"))
        burbuja.background = fondo(if (esUsuario) Color.parseColor("#2563EB") else Color.WHITE, 30f)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.gravity = if (esUsuario) Gravity.END else Gravity.START
        lp.topMargin = 12
        lp.bottomMargin = 12
        burbuja.layoutParams = lp
        mensajes.addView(burbuja)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun agregarImagen(bitmap: Bitmap, pie: String): ImageView {
        val vista = ImageView(this)
        vista.setImageBitmap(bitmap)
        vista.adjustViewBounds = true
        vista.scaleType = ImageView.ScaleType.FIT_CENTER
        val ancho = (resources.displayMetrics.widthPixels * 0.86).toInt()
        val lp = LinearLayout.LayoutParams(ancho, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.START
        lp.topMargin = 12
        vista.layoutParams = lp
        mensajes.addView(vista)
        agregarMensaje("LIRIN (imagen)", pie, false)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
        return vista
    }

    private fun ocupado(si: Boolean, textoEstado: String) {
        for (b in botones) b.isEnabled = !si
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
        agregarMensaje("LIRIN", "No hay internet ahora mismo. LIRIN AI v1.2 trabaja en linea: conecta Wi-Fi o datos moviles y vuelve a intentarlo. Este aviso local es solo eso, un aviso; la IA, las imagenes y la busqueda estan en los servidores gratis.", false)
    }

    private fun enviar() {
        val pregunta = entrada.text.toString().trim()
        if (pregunta.isEmpty()) return
        entrada.setText("")
        agregarMensaje("Tu", pregunta, true)
        if (!hayInternet()) { avisoSinInternet(); return }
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
                try {
                    val s = buscarInternet(pregunta, intentos)
                    runOnUiThread {
                        ocupado(false, "IA en limite - respuesta de busqueda")
                        agregarMensaje("LIRIN (busqueda)", "Los servidores de IA estan en su limite gratis en este momento, asi que busque en internet:\n\n" + s + "\n\nIntentos:\n" + intentos.toString(), false)
                    }
                } catch (e2: Throwable) {
                    runOnUiThread {
                        ocupado(false, "Servidores en limite, intenta de nuevo")
                        agregarMensaje("LIRIN", "No pude conectar con los servidores gratis en este momento. Espera un minuto y pregunta otra vez.\n\nIntentos:\n" + intentos.toString(), false)
                    }
                }
            }
        }
    }

    private fun buscar(consulta: String) {
        if (!hayInternet()) { avisoSinInternet(); return }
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
                    agregarMensaje("LIRIN", "No encontre una respuesta directa en DuckDuckGo ni Wikipedia. Prueba con otras palabras o preguntame con Enviar.\n\nIntentos:\n" + intentos.toString(), false)
                }
            }
        }
    }

    private fun crearImagen(descripcion: String) {
        if (!hayInternet()) { avisoSinInternet(); return }
        ocupado(true, "Generando imagen gratis...")
        ejecutor.execute {
            val intentos = StringBuilder()
            try {
                val r = descargarImagen(descripcion, intentos, 42)
                runOnUiThread {
                    ocupado(false, "En linea - imagen de " + r.second)
                    agregarImagen(r.first, "Imagen generada gratis por " + r.second + " para: \"" + descripcion + "\"\n" + intentos.toString())
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    ocupado(false, "Imagen no disponible ahora")
                    agregarMensaje("LIRIN", "Los generadores de imagen gratis estan en limite ahora. Espera un minuto y prueba otra vez.\n\nIntentos:\n" + intentos.toString(), false)
                }
            }
        }
    }

    private fun storyboard(descripcion: String) {
        if (!hayInternet()) { avisoSinInternet(); return }
        ocupado(true, "Creando storyboard animado (3 escenas)...")
        agregarMensaje("LIRIN", "Te preparo un storyboard animado de 3 escenas. Con la verdad: no es video real de un servidor, porque no hay conector de video gratis sin clave activo; son imagenes generadas que se animan en la app.", false)
        ejecutor.execute {
            val intentos = StringBuilder()
            try {
                val escenas = listOf(
                    descripcion + ", escena inicial, plano amplio, ilustracion cinematografica",
                    descripcion + ", escena del medio, accion y movimiento, ilustracion cinematografica",
                    descripcion + ", escena final, cierre emotivo, ilustracion cinematografica")
                val imagenes = mutableListOf<Bitmap>()
                var servidor = ""
                for ((i, escena) in escenas.withIndex()) {
                    val r = descargarImagen(escena, intentos, 100 + i)
                    imagenes.add(r.first)
                    servidor = r.second
                }
                runOnUiThread {
                    ocupado(false, "Storyboard animado listo - " + servidor)
                    val vista = agregarImagen(imagenes[0], "Storyboard animado (3 escenas, se repite) de \"" + descripcion + "\" - imagenes de " + servidor + ". No es video real de servidor.\n" + intentos.toString())
                    val handler = Handler(Looper.getMainLooper())
                    var paso = 0
                    val animar = object : Runnable {
                        override fun run() {
                            paso++
                            vista.setImageBitmap(imagenes[paso % imagenes.size])
                            if (paso < 18) handler.postDelayed(this, 1400)
                        }
                    }
                    handler.postDelayed(animar, 1400)
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    ocupado(false, "Storyboard no disponible ahora")
                    agregarMensaje("LIRIN", "No pude generar las escenas ahora (limite gratis). Espera un minuto y prueba otra vez.\n\nIntentos:\n" + intentos.toString(), false)
                }
            }
        }
    }

    private fun probarConexion() {
        if (!hayInternet()) { avisoSinInternet(); return }
        ocupado(true, "Probando servidores gratis...")
        agregarMensaje("Tu", "Probar conexion", true)
        ejecutor.execute {
            val intentos = StringBuilder()
            val informe = StringBuilder()
            informe.append("PRUEBA EN VIVO LIRIN AI v1.2\n")
            informe.append("Pregunta IA: Cual es la capital de Republica Dominicana? Responde en espanol en una frase.\n")
            try {
                val r = preguntarIA("Cual es la capital de Republica Dominicana? Responde en espanol en una frase.", intentos)
                informe.append("IA OK - respondio " + r.second + ": \"" + r.first.take(300) + "\"\n")
            } catch (e: Throwable) {
                informe.append("IA: ningun servidor respondio en esta prueba (limite gratis).\n")
            }
            informe.append("Imagen: un faro azul al atardecer en Santo Domingo\n")
            var bitmapPrueba: Bitmap? = null
            var servidorImagen = ""
            try {
                val img = descargarImagen("un faro azul al atardecer en Santo Domingo, ilustracion", intentos, 42)
                bitmapPrueba = img.first
                servidorImagen = img.second
                informe.append("Imagen OK - generada por " + servidorImagen + "\n")
            } catch (e: Throwable) {
                informe.append("Imagen: ningun generador respondio en esta prueba.\n")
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
            val bmp = bitmapPrueba
            runOnUiThread {
                ocupado(false, "En linea - prueba terminada")
                agregarMensaje("LIRIN (prueba)", texto, false)
                if (bmp != null) agregarImagen(bmp, "Imagen de la prueba, generada por " + servidorImagen)
            }
        }
    }

    // ---------- Cadena de IA gratis sin clave secreta ----------

    private fun preguntarIA(pregunta: String, intentos: StringBuilder): Pair<String, String> {
        val cadena: List<Pair<String, () -> String>> = listOf(
            Pair("Pollinations") { pollinations(pregunta) },
            Pair("LLM7 fast") { llm7("fast", pregunta) },
            Pair("LLM7") { llm7("default", pregunta) },
            Pair("Duck.ai") { duckAi(pregunta) })
        for ((nombre, funcion) in cadena) {
            try {
                val t = funcion()
                intentos.append("- " + nombre + ": OK\n")
                return Pair(t, nombre)
            } catch (e: Throwable) {
                intentos.append("- " + nombre + ": " + mensajeError(e) + "\n")
            }
        }
        intentos.append("- Espera 50s por limite gratis y reintento Pollinations\n")
        Thread.sleep(50000)
        val t = pollinations(pregunta)
        intentos.append("- Pollinations (reintento): OK\n")
        return Pair(t, "Pollinations")
    }

    private fun sistema(): String {
        return "Eres LIRIN AI, un asistente amable creado para Daniel. Responde siempre en espanol claro y util. Si no sabes algo actual, dilo con honestidad."
    }

    private fun pollinations(pregunta: String): String {
        val contexto = StringBuilder()
        contexto.append(sistema()).append("\n")
        for (h in historial.takeLast(6)) {
            contexto.append(if (h.first == "user") "Usuario: " else "LIRIN: ").append(h.second.take(500)).append("\n")
        }
        contexto.append("Usuario: ").append(pregunta)
        val codificado = URLEncoder.encode(contexto.toString().take(3000), "UTF-8").replace("+", "%20").replace("*", "%2A")
        val texto = httpGet("https://text.pollinations.ai/" + codificado + "?model=openai&referrer=lirin-ai").trim()
        val bajo = texto.lowercase()
        if (texto.length < 2 || bajo.startsWith("<!doctype") || bajo.startsWith("<html") || bajo.contains("free limit") || bajo.contains("\"error\"")) {
            throw Exception("respuesta no valida o limite alcanzado")
        }
        return texto
    }

    private fun llm7(modelo: String, pregunta: String): String {
        val mensajesJson = JSONArray()
        mensajesJson.put(JSONObject().put("role", "system").put("content", sistema()))
        for (h in historial) {
            mensajesJson.put(JSONObject().put("role", h.first).put("content", h.second.take(1200)))
        }
        mensajesJson.put(JSONObject().put("role", "user").put("content", pregunta))
        val cuerpo = JSONObject().put("model", modelo).put("messages", mensajesJson).toString()
        val respuesta = httpPost("https://api.llm7.io/v1/chat/completions", cuerpo, "Bearer unused", null)
        val choices = JSONObject(respuesta).optJSONArray("choices") ?: throw Exception("respuesta sin choices")
        if (choices.length() == 0) throw Exception("respuesta vacia")
        val texto = choices.getJSONObject(0).optJSONObject("message")?.optString("content", "")?.trim() ?: ""
        if (texto.length < 2) throw Exception("respuesta vacia")
        return texto
    }

    private fun duckAi(pregunta: String): String {
        val conexion = preparar("https://duckduckgo.com/duckchat/v1/status")
        conexion.requestMethod = "GET"
        conexion.setRequestProperty("x-vqd-accept", "1")
        conexion.setRequestProperty("Accept", "*/*")
        conexion.setRequestProperty("Referer", "https://duck.ai/")
        val token: String?
        try {
            conexion.responseCode
            token = conexion.getHeaderField("x-vqd-4")
        } finally {
            conexion.disconnect()
        }
        if (token.isNullOrEmpty()) throw Exception("sin token de sesion")
        val mensajesJson = JSONArray()
        mensajesJson.put(JSONObject().put("role", "user").put("content", sistema() + " " + pregunta))
        val cuerpo = JSONObject().put("model", "gpt-4o-mini").put("messages", mensajesJson).toString()
        val respuesta = httpPost("https://duckduckgo.com/duckchat/v1/chat", cuerpo, null, token)
        val sb = StringBuilder()
        for (linea in respuesta.lines()) {
            if (linea.startsWith("data:")) {
                val dato = linea.substring(5).trim()
                if (dato.isNotEmpty() && dato != "[DONE]") {
                    try { sb.append(JSONObject(dato).optString("message", "")) } catch (e: Throwable) { }
                }
            }
        }
        val texto = sb.toString().trim()
        if (texto.length < 2) throw Exception("respuesta vacia")
        return texto
    }

    // ---------- Imagenes gratis con respaldo ----------

    private fun descargarImagen(descripcion: String, intentos: StringBuilder, semilla: Int): Pair<Bitmap, String> {
        val codificado = URLEncoder.encode(descripcion.take(600), "UTF-8").replace("+", "%20").replace("*", "%2A")
        val bases = listOf(
            Pair("Pollinations image", "https://image.pollinations.ai/prompt/"),
            Pair("Pollinations gen", "https://gen.pollinations.ai/image/"))
        for ((nombre, base) in bases) {
            try {
                val url = base + codificado + "?width=768&height=768&seed=" + semilla + "&nologo=true&referrer=lirin-ai"
                val bytes = httpGetBytes(url)
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw Exception("no es una imagen valida (" + bytes.size + " bytes)")
                intentos.append("- " + nombre + ": OK (" + bytes.size + " bytes)\n")
                return Pair(bitmap, nombre)
            } catch (e: Throwable) {
                intentos.append("- " + nombre + ": " + mensajeError(e) + "\n")
            }
        }
        throw Exception("sin imagen")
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
        val json = JSONObject(httpGet("https://api.duckduckgo.com/?q=" + q + "&format=json&no_html=1&skip_disambig=1"))
        val resumen = json.optString("AbstractText", "").trim()
        if (resumen.isNotEmpty()) {
            val enlace = json.optString("AbstractURL", "")
            return resumen + "\n\nFuente: " + json.optString("AbstractSource", "DuckDuckGo") + (if (enlace.isNotEmpty()) " - " + enlace else "") + " (via DuckDuckGo)"
        }
        val respuesta = json.optString("Answer", "").trim()
        if (respuesta.isNotEmpty()) return respuesta + "\n\nFuente: DuckDuckGo Instant Answer"
        val definicion = json.optString("Definition", "").trim()
        if (definicion.isNotEmpty()) {
            val enlace = json.optString("DefinitionURL", "")
            return definicion + "\n\nFuente: " + json.optString("DefinitionSource", "DuckDuckGo") + (if (enlace.isNotEmpty()) " - " + enlace else "")
        }
        val temas = json.optJSONArray("RelatedTopics")
        if (temas != null) {
            for (i in 0 until temas.length()) {
                val tema = temas.optJSONObject(i) ?: continue
                val texto = tema.optString("Text", "").trim()
                if (texto.isNotEmpty()) {
                    val enlace = tema.optString("FirstURL", "")
                    return texto + "\n\nFuente: DuckDuckGo" + (if (enlace.isNotEmpty()) " - " + enlace else "")
                }
            }
        }
        throw Exception("sin respuesta directa")
    }

    private fun wikipedia(idioma: String, consulta: String): String {
        try {
            val q = URLEncoder.encode(consulta, "UTF-8")
            val url = "https://" + idioma + ".wikipedia.org/w/api.php?action=query&format=json&generator=search&gsrsearch=" + q + "&gsrlimit=1&prop=extracts%7Cinfo&exintro=1&explaintext=1&inprop=url"
            val paginas = JSONObject(httpGet(url)).optJSONObject("query")?.optJSONObject("pages")
                ?: throw Exception("sin resultados")
            val claves = paginas.keys()
            if (!claves.hasNext()) throw Exception("sin resultados")
            val pagina = paginas.getJSONObject(claves.next())
            val extracto = pagina.optString("extract", "").trim()
            if (extracto.isEmpty()) throw Exception("sin extracto")
            val enlace = pagina.optString("fullurl", "")
            return pagina.optString("title", "Wikipedia") + "\n\n" + extracto.take(1500) + "\n\nFuente: Wikipedia (" + idioma + ")" + (if (enlace.isNotEmpty()) " - " + enlace else "")
        } catch (e: Throwable) {
            val titulo = URLEncoder.encode(consulta.trim().replace(" ", "_"), "UTF-8")
            val json = JSONObject(httpGet("https://" + idioma + ".wikipedia.org/api/rest_v1/page/summary/" + titulo))
            val extracto = json.optString("extract", "").trim()
            if (extracto.isEmpty()) throw Exception("sin extracto")
            val enlace = json.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page", "") ?: ""
            return json.optString("title", "Wikipedia") + "\n\n" + extracto.take(1500) + "\n\nFuente: Wikipedia (" + idioma + ")" + (if (enlace.isNotEmpty()) " - " + enlace else "")
        }
    }

    // ---------- HTTP simple, sin librerias ----------

    private fun mensajeError(e: Throwable): String {
        return (e.message ?: e.javaClass.simpleName).take(140)
    }

    private fun preparar(url: String): HttpURLConnection {
        val conexion = URL(url).openConnection() as HttpURLConnection
        conexion.connectTimeout = 20000
        conexion.readTimeout = 90000
        conexion.setRequestProperty("User-Agent", "LIRIN-AI/1.2 (Android; app gratuita de Daniel; github.com/manueldarlin430-lgtm/lirin-ai)")
        conexion.setRequestProperty("Accept", "application/json, text/plain, image/*")
        return conexion
    }

    private fun leerTexto(conexion: HttpURLConnection): String {
        val codigo = conexion.responseCode
        val flujo = if (codigo in 200..299) conexion.inputStream else conexion.errorStream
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
        if (codigo !in 200..299) throw Exception("HTTP " + codigo + " " + texto.take(120).replace("\n", " "))
        return texto
    }

    private fun httpGet(url: String): String {
        val conexion = preparar(url)
        conexion.requestMethod = "GET"
        try { return leerTexto(conexion) } finally { conexion.disconnect() }
    }

    private fun httpGetBytes(url: String): ByteArray {
        val conexion = preparar(url)
        conexion.requestMethod = "GET"
        try {
            val codigo = conexion.responseCode
            if (codigo !in 200..299) {
                val detalle = try { leerTexto(conexion) } catch (e: Throwable) { e.message ?: "" }
                throw Exception("HTTP " + codigo + " " + detalle.take(120))
            }
            val salida = ByteArrayOutputStream()
            val buffer = ByteArray(16384)
            var leidos = conexion.inputStream.read(buffer)
            while (leidos > 0) {
                salida.write(buffer, 0, leidos)
                leidos = conexion.inputStream.read(buffer)
            }
            val bytes = salida.toByteArray()
            if (bytes.size < 10000) throw Exception("imagen muy pequena (" + bytes.size + " bytes)")
            return bytes
        } finally {
            conexion.disconnect()
        }
    }

    private fun httpPost(url: String, cuerpo: String, autorizacion: String?, tokenDuck: String?): String {
        val conexion = preparar(url)
        conexion.requestMethod = "POST"
        conexion.doOutput = true
        conexion.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        if (autorizacion != null) conexion.setRequestProperty("Authorization", autorizacion)
        if (tokenDuck != null) {
            conexion.setRequestProperty("x-vqd-4", tokenDuck)
            conexion.setRequestProperty("Accept", "text/event-stream")
            conexion.setRequestProperty("Referer", "https://duck.ai/")
        }
        try {
            val escritor = OutputStreamWriter(conexion.outputStream, "UTF-8")
            escritor.write(cuerpo)
            escritor.flush()
            escritor.close()
            return leerTexto(conexion)
        } finally {
            conexion.disconnect()
        }
    }
}
