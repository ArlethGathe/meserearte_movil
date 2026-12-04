package com.example.meserearte

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// Vista 11: el mesero confirma o rechaza cada evento asignado.
// La respuesta se guarda en Firestore mediante una transacción y avisa al
// administrador; si el mesero era capitán y no está disponible, deja de serlo.
class DisponibilidadActivity : AppCompatActivity() {

    private lateinit var contenedor: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_disponibilidad)
        findViewById<View>(R.id.disponibilidadRoot).ajustarBarrasDelSistema()
        configurarBarraMesero(R.id.tabDisponibilidad)
        contenedor = findViewById(R.id.llDisponibilidad)

        requerirSesion(Reglas.ROL_MESERO) { usuario ->
            findViewById<TextView>(R.id.tvBienvenidaMesero).text =
                "Hola, ${usuario.nombre}. Indica si puedes asistir a cada evento"
            cargar()
        }
    }

    private fun cargar() {
        Repositorio.misEventos { r ->
            r.onFailure { mostrarSnackbar(it.mensaje()) }
            r.onSuccess {
                sincronizarWidget()
                contenedor.removeAllViews()
                val proximos = DatosEventos.asignadosAlMesero().filter { !it.finalizado }
                for (evento in proximos) agregarTarjeta(evento)
                if (proximos.isEmpty()) {
                    val vacio = TextView(this)
                    vacio.text = "No tienes eventos próximos por confirmar"
                    vacio.setTextColor(getColor(R.color.text_secondary))
                    vacio.setPadding(0, 48, 0, 0)
                    vacio.gravity = android.view.Gravity.CENTER
                    contenedor.addView(vacio)
                }
            }
        }
    }

    private fun agregarTarjeta(evento: Evento) {
        val tarjeta = layoutInflater.inflate(R.layout.item_disponibilidad, contenedor, false)

        val capitan = if (evento.capitanUid == Sesion.uid) " · Eres capitán" else ""
        tarjeta.findViewById<TextView>(R.id.tvDispNombre).text = evento.nombre + capitan
        tarjeta.findViewById<TextView>(R.id.tvDispFecha).text = evento.horario
        tarjeta.findViewById<TextView>(R.id.tvDispLugar).text = evento.lugar

        val estado = tarjeta.findViewById<TextView>(R.id.tvDispEstado)
        val btnSi = tarjeta.findViewById<Button>(R.id.btnDispSi)
        val btnNo = tarjeta.findViewById<Button>(R.id.btnDispNo)

        pintar(evento, estado, btnSi, btnNo)

        btnSi.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("Confirmar disponibilidad")
                .setMessage("¿Confirmas que asistirás a ${evento.nombre}? Después no podrás cambiar tu respuesta desde la app.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Confirmar") { _, _ ->
                    responder(evento, Reglas.RESP_CONFIRMADO, estado, btnSi, btnNo)
                }
                .show()
        }

        // No disponible: pide confirmación con una alerta
        btnNo.setOnClickListener {
            val extra = if (evento.capitanUid == Sesion.uid)
                "\n\nEres el capitán: dejarás de serlo y se avisará al administrador para asignar a otro."
            else ""
            MaterialAlertDialogBuilder(this)
                .setTitle("No disponible")
                .setMessage("¿Confirmas que no estarás disponible para ${evento.nombre}?$extra")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Confirmar") { _, _ ->
                    responder(evento, Reglas.RESP_NO_DISPONIBLE, estado, btnSi, btnNo)
                }
                .show()
        }

        contenedor.addView(tarjeta)
    }

    private fun responder(
        evento: Evento, respuesta: String, estado: TextView, btnSi: Button, btnNo: Button
    ) {
        btnSi.isEnabled = false
        btnNo.isEnabled = false
        Repositorio.responderDisponibilidad(evento, respuesta) { r ->
            btnSi.isEnabled = true
            btnNo.isEnabled = true
            r.onSuccess { actualizado ->
                pintar(actualizado, estado, btnSi, btnNo)
                sincronizarWidget()
                mostrarSnackbar(
                    if (respuesta == Reglas.RESP_CONFIRMADO) "Disponibilidad confirmada: ${evento.nombre}"
                    else "Marcaste no disponible: ${evento.nombre}. Se avisó al administrador"
                )
            }.onFailure {
                mostrarSnackbar(it.mensaje())
                cargar()
            }
        }
    }

    // Etiqueta de estado y botones según la respuesta actual (una sola respuesta)
    private fun pintar(evento: Evento, estado: TextView, btnSi: Button, btnNo: Button) {
        val actual = evento.disponibilidad ?: EstadoEvento.PENDIENTE
        estado.aplicarEstado(actual)
        val pendiente = actual == EstadoEvento.PENDIENTE
        btnSi.visibility = if (pendiente) View.VISIBLE else View.GONE
        btnNo.visibility = if (pendiente) View.VISIBLE else View.GONE
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_mesero, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return if (manejarMenuMesero(item)) true
        else super.onOptionsItemSelected(item)
    }
}
