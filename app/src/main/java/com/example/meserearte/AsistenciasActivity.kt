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

// Registro de asistencias, retardos e inasistencias (capitán).
// Solo se habilita el día del evento y mientras el reporte final no se envíe.
class AsistenciasActivity : AppCompatActivity() {

    private lateinit var barra: ProgressBar
    private lateinit var resumen: TextView
    private lateinit var contenedor: LinearLayout
    private lateinit var btnGuardar: Button

    private var evento: Evento? = null
    private var registros = listOf<RegistroAsistencia>()
    private var editable = false
    private var hayCambios = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_asistencias)
        findViewById<View>(R.id.asistenciasRoot).ajustarBarrasDelSistema()
        configurarBarraCapitan(R.id.tabCapAsistencias)

        barra = findViewById(R.id.progresoAsistencias)
        resumen = findViewById(R.id.tvResumenAsistencias)
        contenedor = findViewById(R.id.contenedorAsistencias)
        btnGuardar = findViewById(R.id.btnGuardarAsistencias)

        btnGuardar.setOnClickListener { confirmarGuardado() }
        findViewById<TextView>(R.id.tvAsistenciasEvento).setOnClickListener {
            if (hayCambios) mostrarSnackbar("Guarda los cambios antes de cambiar de evento")
            else conEventoCapitan { _, lista -> elegirEventoCapitan(lista) { cargar(it) } }
        }

        conEventoCapitan { e, _ -> cargar(e) }
    }

    private fun cargar(e: Evento) {
        evento = e
        hayCambios = false
        Repositorio.obtenerReporte(e) { rr ->
            val enviado = rr.getOrNull()?.enviadoFinal == true
            val habilitada = Reglas.asistenciaHabilitada(e.inicio, e.fin, System.currentTimeMillis())
            editable = habilitada && !enviado

            findViewById<TextView>(R.id.tvAsistenciasEvento).text = buildString {
                append("${e.nombre} · Capitán: ${Sesion.nombre}")
                when {
                    enviado -> append("\nReporte enviado: el registro ya no se puede modificar")
                    !habilitada && e.inicio > System.currentTimeMillis() ->
                        append("\nEl registro se habilita el día del evento (${Formato.fecha(e.inicio)})")
                    !habilitada -> append("\nEl día del evento ya pasó: solo consulta")
                }
            }
            btnGuardar.isEnabled = editable

            Repositorio.asistencias(e) { r ->
                r.onFailure { mostrarSnackbar(it.mensaje()) }
                r.onSuccess { lista ->
                    registros = lista
                    contenedor.removeAllViews()
                    for (registro in lista) agregarTarjeta(registro)
                    if (lista.isEmpty()) {
                        val vacio = TextView(this)
                        vacio.text = "Ningún mesero ha confirmado su asistencia a este evento"
                        vacio.setTextColor(getColor(R.color.text_secondary))
                        vacio.setPadding(0, 32, 0, 0)
                        contenedor.addView(vacio)
                    }
                    actualizarResumen()
                }
            }
        }
    }

    private fun textoHora(registro: RegistroAsistencia): String = when (registro.estado) {
        0 -> "Sin registrar"
        3 -> "No asistió"
        else -> "Llegada: ${registro.hora}"
    }

    private fun agregarTarjeta(registro: RegistroAsistencia) {
        val tarjeta = layoutInflater.inflate(R.layout.item_asistencia, contenedor, false)

        tarjeta.findViewById<TextView>(R.id.tvAsistenciaNombre).text = registro.nombre
        val tvHora = tarjeta.findViewById<TextView>(R.id.tvAsistenciaHora)
        tvHora.text = textoHora(registro)

        val spinner = tarjeta.findViewById<Spinner>(R.id.spEstadoAsistencia)
        spinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, DatosAsistencias.opciones
        )
        spinner.setSelection(registro.estado, false)
        spinner.isEnabled = editable
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit

            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position == registro.estado) return
                registro.estado = position
                hayCambios = true
                // Al registrar asistencia o retardo se toma la hora actual
                if ((position == 1 || position == 2) && registro.hora.isEmpty()) {
                    registro.hora = Formato.horaActual()
                }
                if (position == 0 || position == 3) registro.hora = ""
                tvHora.text = textoHora(registro)
                actualizarResumen()
            }
        }

        // TimePicker para corregir la hora de llegada
        val botonHora = tarjeta.findViewById<Button>(R.id.btnCambiarHora)
        botonHora.isEnabled = editable
        botonHora.setOnClickListener {
            val partes = registro.hora.split(":")
            val horaInicial = partes.getOrNull(0)?.toIntOrNull() ?: 18
            val minutoInicial = partes.getOrNull(1)?.toIntOrNull() ?: 0
            TimePickerDialog(this, { _, h, m ->
                registro.hora = Formato.hora(h, m)
                if (registro.estado == 0 || registro.estado == 3) {
                    registro.estado = 1
                    spinner.setSelection(1, false)
                }
                hayCambios = true
                tvHora.text = textoHora(registro)
                actualizarResumen()
            }, horaInicial, minutoInicial, true).show()
        }

        contenedor.addView(tarjeta)
    }

    private fun actualizarResumen() {
        val registrados = registros.count { it.estado != 0 }
        barra.max = registros.size.coerceAtLeast(1)
        barra.progress = registrados
        resumen.text = "$registrados de ${registros.size} registrados · " +
                "${registros.count { it.estado == 1 }} asistencias · " +
                "${registros.count { it.estado == 2 }} retardos · " +
                "${registros.count { it.estado == 3 }} inasistencias"
    }

    private fun confirmarGuardado() {
        val e = evento ?: return
        if (registros.isEmpty()) { mostrarSnackbar("No hay meseros confirmados"); return }
        val pendientes = registros.count { it.estado == 0 }
        val aviso = if (pendientes == 0) "Se guardará el registro completo del evento."
        else "Quedan $pendientes meseros sin registrar. ¿Guardar de todos modos?"

        MaterialAlertDialogBuilder(this)
            .setTitle("¿Guardar registro de asistencias?")
            .setMessage(aviso)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar") { _, _ ->
                btnGuardar.isEnabled = false
                Repositorio.guardarAsistencias(e, registros) { r ->
                    btnGuardar.isEnabled = editable
                    r.onSuccess {
                        hayCambios = false
                        mostrarSnackbar("Registro de asistencias guardado")
                    }.onFailure { mostrarSnackbar(it.mensaje()) }
                }
            }
            .show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_capitan, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuCapitan(item) || super.onOptionsItemSelected(item)
}
