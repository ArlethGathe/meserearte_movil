package com.example.meserearte

import android.app.TimePickerDialog
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// estado: 0 = Pendiente, 1 = Asistencia, 2 = Retardo, 3 = Inasistencia
private class RegistroAsistencia(val nombre: String, var estado: Int, var hora: String)

// Se guarda fuera de la Activity para conservar el registro mientras la app está abierta
private object DatosAsistencias {
    val opciones = listOf("Pendiente", "Asistencia", "Retardo", "Inasistencia")

    val lista = mutableListOf(
        RegistroAsistencia("María López", 1, "17:40"),
        RegistroAsistencia("Juan Pérez", 1, "17:48"),
        RegistroAsistencia("Ana Torres", 0, ""),
        RegistroAsistencia("Luis Gómez", 2, "18:10")
    )
}

class AsistenciasActivity : AppCompatActivity() {

    private lateinit var barra: ProgressBar
    private lateinit var resumen: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_asistencias)
        findViewById<View>(R.id.asistenciasRoot).ajustarBarrasDelSistema()
        configurarBarraMesero(0)

        barra = findViewById(R.id.progresoAsistencias)
        resumen = findViewById(R.id.tvResumenAsistencias)

        val evento = DatosEventos.proximoDelMesero() ?: DatosEventos.lista.first()
        findViewById<TextView>(R.id.tvAsistenciasEvento).text =
            "${evento.nombre} · Capitán: María López"

        val contenedor = findViewById<LinearLayout>(R.id.contenedorAsistencias)
        for (registro in DatosAsistencias.lista) {
            agregarTarjeta(contenedor, registro)
        }
        actualizarResumen()

        findViewById<Button>(R.id.btnGuardarAsistencias).setOnClickListener {
            confirmarGuardado()
        }
    }

    private fun textoHora(registro: RegistroAsistencia): String = when (registro.estado) {
        0 -> "Sin registrar"
        3 -> "No asistió"
        else -> "Llegada: ${registro.hora}"
    }

    private fun agregarTarjeta(contenedor: LinearLayout, registro: RegistroAsistencia) {
        val tarjeta = layoutInflater.inflate(R.layout.item_asistencia, contenedor, false)

        tarjeta.findViewById<TextView>(R.id.tvAsistenciaNombre).text = registro.nombre
        val tvHora = tarjeta.findViewById<TextView>(R.id.tvAsistenciaHora)
        tvHora.text = textoHora(registro)

        // Spinner con el estado de asistencia
        val spinner = tarjeta.findViewById<Spinner>(R.id.spEstadoAsistencia)
        spinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, DatosAsistencias.opciones
        )
        spinner.setSelection(registro.estado, false)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit

            override fun onItemSelected(
                parent: AdapterView<*>?, view: View?, position: Int, id: Long
            ) {
                if (position == registro.estado) return
                registro.estado = position

                // Al registrar asistencia o retardo se toma la hora actual
                if ((position == 1 || position == 2) && registro.hora.isEmpty()) {
                    registro.hora = Formato.horaActual()
                }
                tvHora.text = textoHora(registro)
                actualizarResumen()
                mostrarSnackbar("${registro.nombre}: ${DatosAsistencias.opciones[position]}")
            }
        }

        // TimePicker para corregir la hora de llegada
        tarjeta.findViewById<Button>(R.id.btnCambiarHora).setOnClickListener {
            val partes = registro.hora.split(":")
            val horaInicial = partes.getOrNull(0)?.toIntOrNull() ?: 18
            val minutoInicial = partes.getOrNull(1)?.toIntOrNull() ?: 0

            TimePickerDialog(this, { _, h, m ->
                registro.hora = Formato.hora(h, m)

                // Si aún no tenía asistencia registrada, se marca como Asistencia
                if (registro.estado == 0 || registro.estado == 3) {
                    registro.estado = 1
                    spinner.setSelection(1, false)
                }
                tvHora.text = textoHora(registro)
                actualizarResumen()
            }, horaInicial, minutoInicial, true).show()
        }

        contenedor.addView(tarjeta)
    }

    private fun actualizarResumen() {
        val lista = DatosAsistencias.lista
        val registrados = lista.count { it.estado != 0 }
        val asistencias = lista.count { it.estado == 1 }
        val retardos = lista.count { it.estado == 2 }
        val inasistencias = lista.count { it.estado == 3 }

        barra.max = lista.size
        barra.progress = registrados
        resumen.text = "$registrados de ${lista.size} registrados · " +
                "$asistencias asistencias · $retardos retardos · " +
                "$inasistencias inasistencias"
    }

    private fun confirmarGuardado() {
        val pendientes = DatosAsistencias.lista.count { it.estado == 0 }
        val aviso = if (pendientes == 0) "Se guardará el registro completo del evento."
        else "Quedan $pendientes meseros sin registrar. ¿Guardar de todos modos?"

        MaterialAlertDialogBuilder(this)
            .setTitle("¿Guardar registro de asistencias?")
            .setMessage(aviso)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar") { _, _ ->
                mostrarSnackbar("Registro de asistencias guardado")
            }
            .show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_mesero, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuMesero(item) || super.onOptionsItemSelected(item)
}
