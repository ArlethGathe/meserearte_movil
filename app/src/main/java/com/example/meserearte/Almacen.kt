package com.example.meserearte

import android.content.Context
import com.google.firebase.firestore.DocumentSnapshot

// Aviso de la bandeja de notificaciones: salas/{s}/notificaciones/{id}
// Se guarda un documento por destinatario para controlar leído / no leído.
data class Aviso(
    val id: String,
    val tipo: String,
    val eventoId: String,
    val evento: String,
    val titulo: String,
    val mensaje: String,
    val fecha: Long,
    val leido: Boolean,
    val remitenteUid: String = "",
    val remitente: String = "",
    val destinatarioUid: String = "",
    val destinatario: String = ""
) {
    companion object {
        fun desde(doc: DocumentSnapshot) = Aviso(
            id = doc.id,
            tipo = doc.getString("tipo") ?: "",
            eventoId = doc.getString("eventoId") ?: "",
            evento = doc.getString("eventoNombre") ?: "",
            titulo = doc.getString("titulo") ?: "",
            mensaje = doc.getString("mensaje") ?: "",
            // serverTimestamp() es nulo hasta que el servidor confirma la escritura
            fecha = doc.getTimestamp("fecha")?.toDate()?.time ?: System.currentTimeMillis(),
            leido = doc.getBoolean("leido") ?: false,
            remitenteUid = doc.getString("remitenteUid") ?: "",
            remitente = doc.getString("remitenteNombre") ?: "",
            destinatarioUid = doc.getString("destinatarioUid") ?: "",
            destinatario = doc.getString("destinatarioNombre") ?: ""
        )
    }
}

// Preferencias locales (SharedPreferences). Ya NO guardan datos del negocio:
// eventos, avisos y perfiles viven en Firestore. Aquí solo quedan opciones
// del dispositivo. La sesión la protege Firebase Authentication (token cifrado
// gestionado por el SDK); nunca se guarda la contraseña.
object Almacen {

    private const val PREFS = "mesereart_prefs"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // «Recordar mi sesión»: si es falso, la sesión de Firebase se cierra al
    // volver a abrir la aplicación.
    fun guardarRecordar(context: Context, recordar: Boolean) {
        prefs(context).edit().putBoolean("recordar", recordar).apply()
    }

    fun recordarSesion(context: Context): Boolean =
        prefs(context).getBoolean("recordar", false)

    // Último correo usado, para autollenar el inicio de sesión
    fun guardarUltimoCorreo(context: Context, correo: String) {
        prefs(context).edit().putString("ultimo_correo", correo).apply()
    }

    fun ultimoCorreo(context: Context): String =
        prefs(context).getString("ultimo_correo", "") ?: ""

    // Ids de avisos que ya se mostraron como notificación del sistema
    fun avisoYaMostrado(context: Context, id: String): Boolean =
        prefs(context).getStringSet("avisos_mostrados", emptySet())?.contains(id) == true

    fun marcarAvisoMostrado(context: Context, id: String) {
        val actuales = prefs(context).getStringSet("avisos_mostrados", emptySet()) ?: emptySet()
        // Se conservan solo los últimos 200 para no crecer sin límite
        val nuevos = (actuales.toList().takeLast(199) + id).toSet()
        prefs(context).edit().putStringSet("avisos_mostrados", nuevos).apply()
    }

    fun borrarSesion(context: Context) {
        prefs(context).edit()
            .remove("recordar")
            .remove("avisos_mostrados")
            .remove("correo")
            .remove("rol")
            .remove("perfil_nombre")
            .remove("avisos")
            .remove("avisos_inicializados")
            .apply()
    }
}
