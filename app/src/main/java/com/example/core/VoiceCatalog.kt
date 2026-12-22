package com.example.core

data class LirinVoiceProfile(
    val id: String,
    val number: Int,
    val displayName: String,
    val category: String,
    val description: String,
    val geminiVoiceName: String,
    val defaultPitch: Float,
    val defaultRate: Float,
    val defaultPauseMs: Int
)

object VoiceCatalog {
    const val DEFAULT_VOICE_ID = "sofia_serena"
    const val PRAYER_VOICE_ID = "valeria_oracion"

    const val NORMAL_VOICE_VOLUME = 0.95f
    const val NORMAL_RATE = 1.0f
    const val NORMAL_PITCH = 1.0f
    const val NORMAL_PAUSE_MS = 350
    const val NORMAL_MUSIC_VOLUME = 0.18f

    /**
     * Elenco de 30 voces normales, naturales y agradables en español,
     * calibradas sin modulaciones artificiales extremas.
     */
    val cast30: List<LirinVoiceProfile> = listOf(
        LirinVoiceProfile("sofia_serena", 1, "Sofía Serena", "Normal agradable", "Cálida, clara y natural para todo uso", "Aoede", 1.00f, 1.00f, 350),
        LirinVoiceProfile("mateo_claro", 2, "Mateo Claro", "Normal agradable", "Masculina amable, cercana y equilibrada", "Puck", 0.98f, 1.00f, 350),
        LirinVoiceProfile("valeria_oracion", 3, "Valeria Paz", "Oración", "Serena, pausada y dulce para oración y reflexión", "Leda", 0.97f, 0.92f, 550),
        LirinVoiceProfile("lucas_oracion", 4, "Lucas Manso", "Oración", "Masculina tranquila, respetuosa y constante", "Charon", 0.95f, 0.92f, 550),
        LirinVoiceProfile("camila_narradora", 5, "Camila Narradora", "Narración", "Firme y fluida para historias y manhwa", "Kore", 1.01f, 1.02f, 320),
        LirinVoiceProfile("diego_cine", 6, "Diego Cine", "Cine", "Profunda pero natural, ideal para tráilers y cine", "Fenrir", 0.94f, 0.97f, 380),
        LirinVoiceProfile("elena_doc", 7, "Elena Documental", "Documental", "Informativa, sobria y de dicción precisa", "Aoede", 0.99f, 0.98f, 360),
        LirinVoiceProfile("sebastian_doc", 8, "Sebastián Crónica", "Documental", "Serena y confiable para datos e historia", "Orus", 0.95f, 0.98f, 360),
        LirinVoiceProfile("renata_anime", 9, "Renata Heroína", "Anime adulto", "Expresiva y decidida para protagonistas adultas", "Kore", 1.03f, 1.03f, 300),
        LirinVoiceProfile("kenji_anime", 10, "Gabriel Mentor", "Anime adulto", "Templada, segura y con carácter adulto", "Fenrir", 0.93f, 0.98f, 320),
        LirinVoiceProfile("lucia_dulce", 11, "Lucía Cuentos", "Niños", "Suave, alegre y muy comprensible para niños", "Zephyr", 1.05f, 0.96f, 400),
        LirinVoiceProfile("tomas_amigo", 12, "Tomás Amigo", "Niños", "Cordial y paciente para relatos familiares", "Puck", 1.02f, 0.96f, 400),
        LirinVoiceProfile("paula_cocina", 13, "Paula Cocina", "Cocina", "Entusiasta y ordenada para recetas paso a paso", "Zephyr", 1.02f, 1.00f, 340),
        LirinVoiceProfile("hector_chef", 14, "Héctor Chef", "Cocina", "Cálida y práctica para explicar preparaciones", "Orus", 0.97f, 0.99f, 340),
        LirinVoiceProfile("marina_comedia", 15, "Marina Chispa", "Comedia", "Ágil y simpática sin perder naturalidad", "Aoede", 1.04f, 1.05f, 260),
        LirinVoiceProfile("bruno_comedia", 16, "Bruno Ingenio", "Comedia", "Jovial y expresiva con buen ritmo cómico", "Puck", 1.01f, 1.04f, 260),
        LirinVoiceProfile("isabel_biblica", 17, "Isabel Salmos", "Bíblica", "Reverente, cálida y solemne", "Leda", 0.97f, 0.93f, 500),
        LirinVoiceProfile("david_biblico", 18, "David Crónicas", "Bíblica", "Pausada, noble y llena de paz", "Charon", 0.93f, 0.93f, 500),
        LirinVoiceProfile("andrea_noticias", 19, "Andrea Hoy", "Noticias", "Directa y profesional para resúmenes diarios", "Kore", 1.00f, 1.03f, 280),
        LirinVoiceProfile("carlos_noticias", 20, "Carlos En Vivo", "Noticias", "Clara y neutral para actualidad e internet", "Orus", 0.97f, 1.02f, 280),
        LirinVoiceProfile("natalia_estudio", 21, "Natalia Tutora", "Estudios", "Didáctica, paciente y fácil de seguir", "Leda", 1.01f, 0.97f, 380),
        LirinVoiceProfile("javier_profe", 22, "Javier Profe", "Estudios", "Estructurada y amigable para explicar temas", "Puck", 0.98f, 0.97f, 380),
        LirinVoiceProfile("claudia_manhwa", 23, "Claudia Manhwa", "Manhwa", "Dramática y envolvente para webcómics narrados", "Aoede", 1.00f, 1.01f, 330),
        LirinVoiceProfile("adrian_manhwa", 24, "Adrián Manhwa", "Manhwa", "Intensa y serena para protagonistas de acción", "Fenrir", 0.94f, 1.00f, 330),
        LirinVoiceProfile("fernanda_musica", 25, "Fernanda Melodía", "Música", "Rítmica y armoniosa para presentaciones musicales", "Zephyr", 1.03f, 0.99f, 340),
        LirinVoiceProfile("nicolas_radio", 26, "Nicolás Radio", "Música", "Estilo locutor de radio nocturna agradable", "Charon", 0.94f, 0.98f, 340),
        LirinVoiceProfile("lorena_series", 27, "Lorena Episodio", "Series", "Versátil y emotiva para capítulos seriados", "Kore", 1.00f, 1.00f, 350),
        LirinVoiceProfile("emilio_series", 28, "Emilio Drama", "Series", "Sobria y envolvente para diálogos dramáticos", "Orus", 0.96f, 0.99f, 350),
        LirinVoiceProfile("sara_joven", 29, "Sara Fresca", "Normal agradable", "Joven adulta amigable y optimista", "Zephyr", 1.03f, 1.01f, 320),
        LirinVoiceProfile("rodrigo_sereno", 30, "Rodrigo Sereno", "Normal agradable", "Voz madura, amable y muy descansada al oído", "Charon", 0.94f, 0.96f, 380)
    )

    fun byId(id: String?): LirinVoiceProfile =
        cast30.firstOrNull { it.id == id } ?: cast30.first()
}
