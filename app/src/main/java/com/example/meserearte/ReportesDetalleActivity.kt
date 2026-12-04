package com.example.meserearte

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.chip.ChipGroup

// Vista 8: reportes de asistencia (con evaluación), incidencias y uniformes
class ReportesDetalleActivity : AppCompatActivity() {

    private var seccion = R.id.chipRepAsistencia
    private var eventos = listOf<Evento>()
    private var reportes = listOf<Reporte>()
    private var incidencias = listOf<Incidencia>()
    // eventoId -> registros de asistencia de los eventos finalizados
    private val asistencias = mutableMapOf<String, List<RegistroAsistencia>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reportes_detalle)
        findViewById<View>(R.id.reportesDetalleRoot).ajustarBarrasDelSistema()
        configurarBarraAdmin(R.id.tabReportes)

        findViewById<ChipGroup>(R.id.chipTipoReporte)
            .setOnCheckedStateChangeListener { _, ids ->
                seccion = ids.firstOrNull() ?: R.id.chipRepAsistencia
                mostrar()
            }
        findViewById<Button>(R.id.btnNuevaIncidencia).setOnClickListener {
            mostrarDialogoIncidencia(eventos.sortedByDescending { it.inicio }) { cargar() }
        }
        requerirSesion(Reglas.ROL_ADMIN) { cargar() }
    }

    private fun cargar() {
        val salaId = Sesion.salaId
        Repositorio.eventosDeSala(salaId) { re ->
            eventos = re.getOrDefault(emptyList())
            Repositorio.reportesDeSala(salaId) { rr ->
                reportes = rr.getOrDefault(emptyList())
                Repositorio.incidenciasDeSala(salaId) { ri ->
                    incidencias = ri.getOrDefault(emptyList())
                    cargarAsistencias()
                }
            }
        }
    }

    // Una consulta por evento finalizado con personal
    private fun cargarAsistencias() {
        val finalizados = eventos.filter { it.finalizado && it.personal.isNotEmpty() }
        asistencias.clear()
        if (finalizados.isEmpty()) { mostrar(); return }
        var faltan = finalizados.size
        for (e in finalizados) {
            Repositorio.asistencias(e) { r ->
                asistencias[e.id] = r.getOrDefault(emptyList())
                faltan--
                if (faltan == 0) mostrar()
            }
        }
    }

    private fun mostrar() {
        val contenedor = findViewById<LinearLayout>(R.id.llReporteDetalle)
        val subtitulo = findViewById<TextView>(R.id.tvDetalleSubtitulo)
        val vacio = findViewById<TextView>(R.id.tvDetalleVacio)
        val btnIncidencia = findViewById<Button>(R.id.btnNuevaIncidencia)

        contenedor.removeAllViews()
        vacio.visibility = View.GONE
        btnIncidencia.visibility = View.GONE

        when (seccion) {
            R.id.chipRepIncidencias -> {
                subtitulo.text = "Incidencias reportadas en los eventos"
                btnIncidencia.visibility = View.VISIBLE
                llenarIncidencias(contenedor, incidencias)
                if (incidencias.isEmpty()) vacio.visibility = View.VISIBLE
            }
            R.id.chipRepUniformes -> {
                subtitulo.text = "Cumplimiento del uniforme por evento (según el reporte del capitán)"
                val conEvaluacion = reportes.filter { it.enviadoFinal && it.evaluaciones.isNotEmpty() }
                    .sortedByDescending { it.inicio }
                for (r in conEvaluacion) {
                    val total = r.evaluaciones.size
                    val completos = r.evaluaciones.values.count { it.uniforme }
                    val porcentaje = Math.round(completos * 100f / total)
                    val requerido = DatosEventos.buscar(r.eventoId)?.uniforme ?: ""
                    agregarFila(
                        contenedor, r.eventoNombre, requerido.ifEmpty { "Uniforme indicado" },
                        "$completos de $total con uniforme completo ($porcentaje%)",
                        porcentaje
                    )
                }
                if (conEvaluacion.isEmpty()) vacio.visibility = View.VISIBLE
            }
            else -> {
                subtitulo.text = "Asistencia y evaluación por mesero (eventos finalizados)"
                mostrarPorMesero(contenedor)
                if (contenedor.childCount == 0) vacio.visibility = View.VISIBLE
            }
        }
    }

    private fun mostrarPorMesero(contenedor: LinearLayout) {
        data class Acumulado(var nombre: String, var asist: Int = 0, var ret: Int = 0,
                             var inas: Int = 0, val notas: MutableList<Float> = mutableListOf())
        val porMesero = mutableMapOf<String, Acumulado>()
        for ((_, lista) in asistencias) {
            for (r in lista) {
                val a = porMesero.getOrPut(r.uid) { Acumulado(r.nombre) }
                when (r.estado) { 1 -> a.asist++; 2 -> a.ret++; 3 -> a.inas++ }
            }
        }
        for (rep in reportes.filter { it.enviadoFinal }) {
            for ((uid, ev) in rep.evaluaciones) {
                porMesero.getOrPut(uid) { Acumulado(ev.nombre) }.notas.add(ev.promedio)
            }
        }
        for (m in porMesero.values.sortedBy { it.nombre.lowercase() }) {
            val total = m.asist + m.ret + m.inas
            val porcentaje = if (total == 0) 0 else Math.round(m.asist * 100f / total)
            val evaluacion = if (m.notas.isEmpty()) "Sin evaluación"
            else "Evaluación promedio: ${"%.1f".format(m.notas.average())} / 5"
            agregarFila(
                contenedor, m.nombre,
                "${m.asist} asistencias · ${m.ret} retardos · ${m.inas} inasistencias",
                "Asistencia puntual: $porcentaje% · $evaluacion",
                porcentaje
            )
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_admin, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuAdmin(item) || super.onOptionsItemSelected(item)
}
