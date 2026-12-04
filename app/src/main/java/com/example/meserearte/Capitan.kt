package com.example.meserearte

import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// El capitán no es un rol permanente: estas pantallas solo funcionan para
// eventos donde el mesero con sesión figura como capitanUid. Las reglas de
// Firestore vuelven a comprobarlo en cada lectura y escritura.

// Evento elegido por el capitán (o el más cercano). Si el mesero no es capitán
// de ningún evento, se le avisa y vuelve al modo mesero.
fun AppCompatActivity.conEventoCapitan(alListo: (Evento, List<Evento>) -> Unit) {
    requerirSesion(Reglas.ROL_MESERO) {
        Repositorio.misEventos { r ->
            if (isFinishing || isDestroyed) return@misEventos
            r.onFailure { mostrarSnackbar(it.mensaje()) }
            r.onSuccess {
                val propios = DatosEventos.comoCapitan()
                if (propios.isEmpty()) {
                    MaterialAlertDialogBuilder(this)
                        .setTitle("Sin eventos como capitán")
                        .setMessage("El administrador aún no te designa como capitán de un evento, " +
                                "o la designación fue retirada.")
                        .setCancelable(false)
                        .setPositiveButton("Volver") { _, _ -> volverAModoMesero() }
                        .show()
                    return@onSuccess
                }
                val elegido = propios.firstOrNull { it.id == Sesion.eventoCapitanId }
                    ?: propios.firstOrNull { !it.finalizado }
                    ?: propios.last()
                Sesion.eventoCapitanId = elegido.id
                alListo(elegido, propios)
            }
        }
    }
}

// Permite cambiar de evento cuando el mesero es capitán de varios
fun AppCompatActivity.elegirEventoCapitan(eventos: List<Evento>, alElegir: (Evento) -> Unit) {
    if (eventos.size < 2) {
        mostrarSnackbar("Solo eres capitán de este evento")
        return
    }
    val etiquetas = eventos.map {
        "${it.nombre}\n${Formato.fecha(it.inicio)}${if (it.finalizado) " · Finalizado" else ""}"
    }.toTypedArray()
    MaterialAlertDialogBuilder(this)
        .setTitle("Mis eventos como capitán")
        .setItems(etiquetas) { _, i ->
            Sesion.eventoCapitanId = eventos[i].id
            alElegir(eventos[i])
        }
        .setNegativeButton("Cerrar", null)
        .show()
}
