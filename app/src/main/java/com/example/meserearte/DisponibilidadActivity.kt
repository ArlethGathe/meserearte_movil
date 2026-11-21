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

class DisponibilidadActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_disponibilidad)
        findViewById<View>(R.id.disponibilidadRoot).ajustarBarrasDelSistema()

        // Barra superior, pestañas y correo del mesero
        configurarBarraMesero(R.id.tabDisponibilidad)

        val correo = intent.getStringExtra(EXTRA_CORREO) ?: ""
        if (correo.isNotEmpty()) {
            findViewById<TextView>(R.id.tvBienvenidaMesero).text =
                "Hola, $correo. Indica si puedes asistir a cada evento"
        }

        // Una tarjeta por cada evento asignado, con el estado que ya tenía
        val contenedor = findViewById<LinearLayout>(R.id.llDisponibilidad)
        for (evento in DatosEventos.asignadosAlMesero()) {
            agregarTarjeta(contenedor, evento)
        }
    }

    private fun agregarTarjeta(contenedor: LinearLayout, evento: Evento) {
        val tarjeta = layoutInflater.inflate(R.layout.item_disponibilidad, contenedor, false)

        tarjeta.findViewById<TextView>(R.id.tvDispNombre).text = evento.nombre
        tarjeta.findViewById<TextView>(R.id.tvDispFecha).text = evento.fecha
        tarjeta.findViewById<TextView>(R.id.tvDispLugar).text = evento.lugar

        val estado = tarjeta.findViewById<TextView>(R.id.tvDispEstado)
        val btnSi = tarjeta.findViewById<Button>(R.id.btnDispSi)
        val btnNo = tarjeta.findViewById<Button>(R.id.btnDispNo)

        pintar(evento, estado, btnSi, btnNo)

        // Disponible: cambia la etiqueta y permite deshacer
        btnSi.setOnClickListener {
            val anterior = evento.disponibilidad
            cambiar(evento, EstadoEvento.CONFIRMADA, estado, btnSi, btnNo)

            mostrarSnackbar("Disponibilidad confirmada: ${evento.nombre}", "Deshacer") {
                cambiar(evento, anterior, estado, btnSi, btnNo)
            }
        }

        // No disponible: pide confirmación con una alerta
        btnNo.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("No disponible")
                .setMessage("¿Confirmas que no estarás disponible para este evento?")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Confirmar") { _, _ ->
                    val anterior = evento.disponibilidad
                    cambiar(evento, EstadoEvento.NO_DISPONIBLE, estado, btnSi, btnNo)

                    mostrarSnackbar("Marcaste no disponible: ${evento.nombre}", "Deshacer") {
                        cambiar(evento, anterior, estado, btnSi, btnNo)
                    }
                }
                .show()
        }

        contenedor.addView(tarjeta)
    }

    // Guarda la respuesta, repinta la tarjeta y actualiza el widget de inmediato
    private fun cambiar(
        evento: Evento,
        nuevo: EstadoEvento?,
        estado: TextView,
        btnSi: Button,
        btnNo: Button
    ) {
        evento.disponibilidad = nuevo
        pintar(evento, estado, btnSi, btnNo)
        sincronizarWidget()
    }

    // Etiqueta de estado y botones según la respuesta actual
    private fun pintar(evento: Evento, estado: TextView, btnSi: Button, btnNo: Button) {
        val actual = evento.disponibilidad ?: EstadoEvento.PENDIENTE
        estado.aplicarEstado(actual)
        btnSi.visibility = if (actual == EstadoEvento.CONFIRMADA) View.GONE else View.VISIBLE
        btnNo.visibility = if (actual == EstadoEvento.NO_DISPONIBLE) View.GONE else View.VISIBLE
    }

    // Inflar el menú del mesero
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_mesero, menu)
        return true
    }

    // Atender las opciones del menú
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return if (manejarMenuMesero(item)) true
        else super.onOptionsItemSelected(item)
    }
}
