package com.example.meserearte

import android.content.DialogInterface
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// Vista 17: reporte final del evento e historial de los eventos que coordinó
class ReportesCapitanActivity : AppCompatActivity() {

    private var filtro = R.id.chipCapTodos
    private var evento: Evento? = null
    private var propios = listOf<Evento>()
    private var reportes = listOf<Reporte>()
    private var incidencias = listOf<Incidencia>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reportes_capitan)
        findViewById<View>(R.id.reportesCapitanRoot).ajustarBarrasDelSistema()
        configurarBarraCapitan(R.id.tabCapReportes)

        findViewById<ChipGroup>(R.id.chipFiltroCap)
            .setOnCheckedStateChangeListener { _, ids ->
                filtro = ids.firstOrNull() ?: R.id.chipCapTodos
                mostrar()
            }

        // La incidencia reportada aquí también aparece en los reportes del administrador
        findViewById<Button>(R.id.btnReportarIncidencia).setOnClickListener {
            mostrarDialogoIncidencia(propios) { cargar() }
        }
        findViewById<Button>(R.id.btnCompartirReporteCap).setOnClickListener {
            compartirTexto(
                "Reporte del capitán · MesereArte",
                DatosReportes.resumenTexto(
                    "Reporte del capitán ${Sesion.nombre} · MesereArte", filtrados(), incidencias
                )
            )
        }
        findViewById<Button>(R.id.btnReporteFinal).setOnClickListener { abrirReporteFinal() }
        findViewById<TextView>(R.id.tvCapReporteEvento).setOnClickListener {
            elegirEventoCapitan(propios) { evento = it; mostrarEstadoReporte() }
        }

        cargar()
    }

    private fun cargar() {
        conEventoCapitan { e, lista ->
            evento = e
            propios = lista
            Repositorio.reportesComoCapitan { rr ->
                reportes = rr.getOrDefault(emptyList())
                Repositorio.incidenciasPropias { ri ->
                    incidencias = ri.getOrDefault(emptyList())
                    mostrar()
                    mostrarEstadoReporte()
                }
            }
        }
    }

    private fun filtrados(): List<HistorialEvento> =
        DatosReportes.historial(propios, reportes).filter {
            filtro != R.id.chipCapConIncid ||
                    DatosReportes.incidenciasDe(it.eventoId, incidencias) > 0
        }

    private fun mostrar() {
        val lista = filtrados()
        llenarHistorial(findViewById(R.id.llHistorialCap), lista, incidencias) { h ->
            propios.firstOrNull { it.id == h.eventoId }?.let { e ->
                Sesion.eventoCapitanId = e.id
                evento = e
                mostrarEstadoReporte()
                abrirReporteFinal()
            }
        }
        llenarIncidencias(findViewById(R.id.llIncidenciasCap), incidencias)

        findViewById<TextView>(R.id.tvCapResEventos).text = lista.size.toString()
        findViewById<TextView>(R.id.tvCapResAsistencia).text =
            "${DatosReportes.asistenciaPromedio(lista)}%"
        findViewById<TextView>(R.id.tvCapResIncidencias).text = incidencias.size.toString()
        findViewById<TextView>(R.id.tvCapHistorialVacio).visibility =
            if (lista.isEmpty()) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.tvCapIncidenciasVacio).visibility =
            if (incidencias.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun mostrarEstadoReporte() {
        val e = evento ?: return
        val reporte = reportes.firstOrNull { it.eventoId == e.id }
        val habilitado = Reglas.reporteHabilitado(e.inicio, System.currentTimeMillis())
        val varios = if (propios.size > 1) "  ▾" else ""
        findViewById<TextView>(R.id.tvCapReporteEvento).text = "Reporte final · ${e.nombre}$varios"
        findViewById<TextView>(R.id.tvCapReporteEstado).text = when {
            reporte?.enviadoFinal == true ->
                "Enviado el ${Formato.fechaHora(reporte.enviado)}. Ya no se puede modificar."
            !habilitado -> "Se habilita el día del evento (${Formato.fecha(e.inicio)})"
            reporte != null -> "Borrador guardado. Complétalo y envíalo al administrador."
            else -> "Pendiente. Registra las asistencias y evalúa al equipo."
        }
        val boton = findViewById<Button>(R.id.btnReporteFinal)
        boton.isEnabled = habilitado || reporte?.enviadoFinal == true
        boton.text = when {
            reporte?.enviadoFinal == true -> "Ver reporte enviado"
            reporte != null -> "Continuar reporte"
            else -> "Elaborar reporte final"
        }
    }

    private fun abrirReporteFinal() {
        val e = evento ?: return
        Repositorio.obtenerReporte(e) { rr ->
            val reporte = rr.getOrNull()
            if (reporte?.enviadoFinal == true) { verReporte(reporte); return@obtenerReporte }
            if (!Reglas.reporteHabilitado(e.inicio, System.currentTimeMillis())) {
                mostrarSnackbar("El reporte se habilita el día del evento"); return@obtenerReporte
            }
            Repositorio.asistencias(e) { ra ->
                ra.onFailure { mostrarSnackbar(it.mensaje()) }
                ra.onSuccess { registros -> dialogoReporte(e, registros, reporte) }
            }
        }
    }

    private fun dialogoReporte(e: Evento, registros: List<RegistroAsistencia>, previo: Reporte?) {
        val vista = layoutInflater.inflate(R.layout.dialogo_reporte_final, null)
        val contenedor = vista.findViewById<LinearLayout>(R.id.llRepEvaluaciones)
        val comentarios = vista.findViewById<EditText>(R.id.etRepComentarios)
        comentarios.setText(previo?.comentarios ?: "")

        vista.findViewById<TextView>(R.id.tvRepResumen).text =
            "${e.nombre} · ${Formato.fecha(e.inicio)}\n" +
                    "${registros.size} confirmados · ${registros.count { it.estado == 1 }} asistencias · " +
                    "${registros.count { it.estado == 2 }} retardos · " +
                    "${registros.count { it.estado == 3 }} inasistencias · " +
                    "${registros.count { it.estado == 0 }} sin registrar"

        val calificaciones = listOf("—", "1", "2", "3", "4", "5")
        // Se evalúa a quienes asistieron (con o sin retardo), excepto al capitán
        val evaluables = registros.filter { (it.estado == 1 || it.estado == 2) && it.uid != e.capitanUid }
        val filas = evaluables.map { r ->
            val fila = layoutInflater.inflate(R.layout.item_evaluacion, contenedor, false)
            fila.findViewById<TextView>(R.id.tvEvalNombre).text = r.nombre
            val previa = previo?.evaluaciones?.get(r.uid)
            val spinners = listOf(R.id.spEvalDesempeno, R.id.spEvalPuntualidad, R.id.spEvalActitud)
                .mapIndexed { i, id ->
                    fila.findViewById<Spinner>(id).apply {
                        adapter = ArrayAdapter(this@ReportesCapitanActivity,
                            android.R.layout.simple_spinner_dropdown_item, calificaciones)
                        val valor = when (i) {
                            0 -> previa?.desempeno; 1 -> previa?.puntualidad; else -> previa?.actitud
                        } ?: 0
                        setSelection(valor.coerceIn(0, 5))
                    }
                }
            val uniforme = fila.findViewById<CheckBox>(R.id.cbEvalUniforme)
            uniforme.isChecked = previa?.uniforme ?: true
            contenedor.addView(fila)
            Triple(r, spinners, uniforme)
        }
        if (evaluables.isEmpty()) {
            val vacio = TextView(this)
            vacio.text = "No hay meseros con asistencia para evaluar"
            vacio.setTextColor(getColor(R.color.text_secondary))
            contenedor.addView(vacio)
        }

        fun leerEvaluaciones(): Map<String, Evaluacion> = filas.associate { (r, sp, cb) ->
            r.uid to Evaluacion(r.nombre, sp[0].selectedItemPosition,
                sp[1].selectedItemPosition, sp[2].selectedItemPosition, cb.isChecked)
        }

        val dialogo = MaterialAlertDialogBuilder(this)
            .setTitle("Reporte final")
            .setView(vista)
            .setNegativeButton("Cancelar", null)
            .setNeutralButton("Guardar borrador", null)
            .setPositiveButton("Enviar", null)
            .create()

        fun guardar(enviar: Boolean) {
            Repositorio.guardarReporte(e, registros, leerEvaluaciones(),
                comentarios.text.toString().trim(), enviar) { r ->
                r.onSuccess {
                    dialogo.dismiss()
                    mostrarSnackbar(if (enviar) "Reporte enviado al administrador" else "Borrador guardado")
                    cargar()
                }.onFailure {
                    android.widget.Toast.makeText(this, it.mensaje(), android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }

        dialogo.setOnShowListener {
            dialogo.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener { guardar(false) }
            dialogo.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                MaterialAlertDialogBuilder(this)
                    .setTitle("¿Enviar el reporte final?")
                    .setMessage("Después de enviarlo no podrás modificarlo ni cambiar las asistencias.")
                    .setNegativeButton("Revisar", null)
                    .setPositiveButton("Enviar") { _, _ -> guardar(true) }
                    .show()
            }
        }
        dialogo.show()
    }

    private fun verReporte(r: Reporte) {
        val texto = buildString {
            append("${r.eventoNombre} · ${Formato.fecha(r.inicio)}\n")
            append("Asistencias: ${r.asistencias} · Retardos: ${r.retardos} · Inasistencias: ${r.inasistencias}\n")
            if (r.evaluaciones.isNotEmpty()) {
                append("\nEvaluaciones (desempeño/puntualidad/actitud):\n")
                r.evaluaciones.values.forEach {
                    append("• ${it.nombre}: ${it.desempeno}/${it.puntualidad}/${it.actitud}")
                    if (!it.uniforme) append(" · uniforme incompleto")
                    append("\n")
                }
            }
            if (r.comentarios.isNotEmpty()) append("\nComentarios: ${r.comentarios}")
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Reporte enviado")
            .setMessage(texto)
            .setNeutralButton("Compartir") { _, _ -> compartirTexto("Reporte final: ${r.eventoNombre}", texto) }
            .setPositiveButton("Cerrar", null)
            .show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_capitan, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuCapitan(item) || super.onOptionsItemSelected(item)
}
