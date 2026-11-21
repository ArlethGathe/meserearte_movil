package com.example.meserearte

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// Aviso de la bandeja de notificaciones del mesero
data class Aviso(
    val id: Long,
    val tipo: String,
    val evento: String,
    val titulo: String,
    val mensaje: String,
    val fecha: Long,
    val leido: Boolean
)

// Preferencias compartidas (SharedPreferences): sesión, perfil y avisos
object Almacen {

    private const val PREFS = "mesereart_prefs"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------- Sesión ----------

    fun guardarSesion(context: Context, correo: String, rol: String, recordar: Boolean) {
        prefs(context).edit()
            .putString("correo", correo)
            .putString("rol", rol)
            .putBoolean("recordar", recordar)
            .apply()
    }

    // Devuelve (correo, rol) solo si el usuario marcó «Recordar mi sesión»
    fun sesionRecordada(context: Context): Pair<String, String>? {
        val p = prefs(context)
        if (!p.getBoolean("recordar", false)) return null
        val correo = p.getString("correo", null) ?: return null
        val rol = p.getString("rol", null) ?: return null
        return Pair(correo, rol)
    }

    fun correoActual(context: Context): String =
        prefs(context).getString("correo", "") ?: ""

    fun borrarSesion(context: Context) {
        prefs(context).edit()
            .remove("correo")
            .remove("rol")
            .remove("recordar")
            .apply()
    }

    // ---------- Perfil del mesero ----------

    fun nombrePerfil(context: Context): String {
        val guardado = prefs(context).getString("perfil_nombre", null)
        if (!guardado.isNullOrBlank()) return guardado
        // Nombre por defecto: la parte del correo antes de la arroba
        val base = correoActual(context).substringBefore("@")
        return if (base.isBlank()) "Mesero"
        else base.replaceFirstChar { it.uppercase() }
    }

    fun guardarNombrePerfil(context: Context, nombre: String) {
        prefs(context).edit().putString("perfil_nombre", nombre).apply()
    }

    fun recordatoriosActivos(context: Context): Boolean =
        prefs(context).getBoolean("perfil_recordatorios", true)

    fun guardarRecordatorios(context: Context, activos: Boolean) {
        prefs(context).edit().putBoolean("perfil_recordatorios", activos).apply()
    }

    // ---------- Bandeja de avisos del mesero ----------

    fun leerAvisos(context: Context): List<Aviso> {
        val p = prefs(context)

        // La primera vez se cargan dos avisos de ejemplo
        if (!p.getBoolean("avisos_inicializados", false)) {
            val ahora = System.currentTimeMillis()
            val ejemplo = listOf(
                Aviso(
                    ahora - 2 * 3_600_000L, "Recordatorio", "Boda Hernández & Ruiz",
                    "Recordatorio: Boda Hernández & Ruiz",
                    "Presentarse 45 minutos antes en Hacienda Santa Elena.",
                    ahora - 2 * 3_600_000L, false
                ),
                Aviso(
                    ahora - 26 * 3_600_000L, "Uniforme actualizado", "Graduación ESCOM",
                    "Uniforme actualizado: Graduación ESCOM",
                    "Camisa blanca y pantalón negro.",
                    ahora - 26 * 3_600_000L, false
                )
            )
            escribirAvisos(context, ejemplo)
            p.edit().putBoolean("avisos_inicializados", true).apply()
            return ejemplo
        }

        return try {
            val arreglo = JSONArray(p.getString("avisos", "[]"))
            val resultado = mutableListOf<Aviso>()
            for (i in 0 until arreglo.length()) {
                val o = arreglo.getJSONObject(i)
                resultado.add(
                    Aviso(
                        o.getLong("id"),
                        o.optString("tipo"),
                        o.optString("evento"),
                        o.optString("titulo"),
                        o.optString("mensaje"),
                        o.getLong("fecha"),
                        o.optBoolean("leido", false)
                    )
                )
            }
            resultado.sortedByDescending { it.fecha }
        } catch (e: JSONException) {
            emptyList()
        }
    }

    private fun escribirAvisos(context: Context, avisos: List<Aviso>) {
        val arreglo = JSONArray()
        for (a in avisos) {
            arreglo.put(
                JSONObject()
                    .put("id", a.id)
                    .put("tipo", a.tipo)
                    .put("evento", a.evento)
                    .put("titulo", a.titulo)
                    .put("mensaje", a.mensaje)
                    .put("fecha", a.fecha)
                    .put("leido", a.leido)
            )
        }
        prefs(context).edit().putString("avisos", arreglo.toString()).apply()
    }

    fun agregarAviso(context: Context, aviso: Aviso) {
        escribirAvisos(context, leerAvisos(context) + aviso)
    }

    fun marcarLeido(context: Context, id: Long) {
        escribirAvisos(
            context,
            leerAvisos(context).map { if (it.id == id) it.copy(leido = true) else it }
        )
    }

    fun marcarTodosLeidos(context: Context) {
        escribirAvisos(context, leerAvisos(context).map { it.copy(leido = true) })
    }
}
