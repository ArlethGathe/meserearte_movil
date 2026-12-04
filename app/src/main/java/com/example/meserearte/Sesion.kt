package com.example.meserearte

import android.app.Activity
import android.content.Intent
import com.google.firebase.auth.FirebaseAuth

// Usuario con sesión abierta. Firebase Authentication conserva el token;
// aquí solo se guarda en memoria el perfil leído de Firestore.
object Sesion {

    var usuario: Usuario? = null

    val uid: String
        get() = usuario?.uid ?: FirebaseAuth.getInstance().currentUser?.uid ?: ""

    val salaId: String get() = usuario?.salaId ?: ""

    val nombre: String get() = usuario?.nombreCompleto ?: ""

    // Evento elegido por el mesero en modo capitán
    var eventoCapitanId: String? = null

    fun limpiar() {
        usuario = null
        eventoCapitanId = null
        DatosEventos.lista.clear()
    }
}

// Garantiza que haya una sesión válida antes de mostrar datos.
// Si el proceso se reinició, vuelve a leer el perfil; si no hay sesión
// o el rol no corresponde a la pantalla, regresa al inicio de sesión.
fun Activity.requerirSesion(rolEsperado: String?, alListo: (Usuario) -> Unit) {
    val actual = Sesion.usuario
    if (actual != null && (rolEsperado == null || actual.rol == rolEsperado)) {
        alListo(actual)
        return
    }
    val cuenta = FirebaseAuth.getInstance().currentUser
    if (cuenta == null) {
        irAlLogin()
        return
    }
    Repositorio.cargarPerfil(cuenta.uid) { resultado ->
        if (isFinishing || isDestroyed) return@cargarPerfil
        resultado.onSuccess { usuario ->
            if (rolEsperado != null && usuario.rol != rolEsperado) {
                irAlLogin()
            } else {
                Sesion.usuario = usuario
                Notificaciones.escuchar(applicationContext, usuario)
                alListo(usuario)
            }
        }.onFailure { irAlLogin() }
    }
}

fun Activity.irAlLogin() {
    val intent = Intent(this, LoginActivity::class.java)
    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    startActivity(intent)
    finish()
}
