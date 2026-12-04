package com.example.meserearte

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.chip.ChipGroup

// Vista 6: historial de eventos realizados con sus estadísticas
class ReportesActivity : AppCompatActivity() {

    private var texto = ""
    private var filtro = R.id.chipHistTodos
    private var historial = listOf<HistorialEvento>()
    private var incidencias = listOf<Incidencia>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reportes)
        findViewById<View>(R.id.reportesRoot).ajustarBarrasDelSistema()
        configurarBarraAdmin(R.id.tabReportes)

        findViewById<EditText>(R.id.etBuscarHistorial).doAfterTextChanged {
            texto = it?.toString() ?: ""
            mostrar()
        }
        findViewById<ChipGroup>(R.id.chipFiltroHistorial)
            .setOnCheckedStateChangeListener { _, ids ->
                filtro = ids.firstOrNull() ?: R.id.chipHistTodos
                mostrar()
            }
        findViewById<Button>(R.id.btnReportesDetalle).setOnClickListener {
            abrirSeccionAdmin(ReportesDetalleActivity::class.java)
        }
        // Intent implícito: compartir el resumen con otra aplicación
        findViewById<Button>(R.id.btnCompartirResumen).setOnClickListener {
            compartirTexto(
                "Resumen de eventos · MesereArte",
                DatosReportes.resumenTexto("Resumen de eventos · MesereArte", filtrados(), incidencias)
            )
        }
    }

    // Se actualiza al volver por si llegó un reporte o incidencia nueva
    override fun onResume() {
        super.onResume()
        requerirSesion(Reglas.ROL_ADMIN) { cargar(it.salaId) }
    }

    private fun cargar(salaId: String) {
        Repositorio.eventosDeSala(salaId) { re ->
            re.onFailure { mostrarSnackbar(it.mensaje()) }
            val eventos = re.getOrDefault(emptyList())
            Repositorio.reportesDeSala(salaId) { rr ->
                val reportes = rr.getOrDefault(emptyList())
                Repositorio.incidenciasDeSala(salaId) { ri ->
                    incidencias = ri.getOrDefault(emptyList())
                    historial = DatosReportes.historial(eventos, reportes)
                    mostrar()
                }
            }
        }
    }

    private fun filtrados(): List<HistorialEvento> =
        historial.filter { evento ->
            val n = DatosReportes.incidenciasDe(evento.eventoId, incidencias)
            (evento.nombre.contains(texto.trim(), ignoreCase = true) ||
                    evento.capitan.contains(texto.trim(), ignoreCase = true)) && when (filtro) {
                R.id.chipHistConIncid -> n > 0
                R.id.chipHistSinIncid -> n == 0
                else -> true
            }
        }

    private fun mostrar() {
        val lista = filtrados()
        llenarHistorial(findViewById(R.id.llHistorial), lista, incidencias) { h ->
            if (DatosEventos.buscar(h.eventoId) != null) {
                val intent = Intent(this, EventoDetalleActivity::class.java)
                intent.putExtra(EXTRA_EVENTO_ID, h.eventoId)
                startActivity(intent)
            }
        }
        findViewById<TextView>(R.id.tvResEventos).text = lista.size.toString()
        findViewById<TextView>(R.id.tvResAsistencia).text =
            "${DatosReportes.asistenciaPromedio(lista)}%"
        findViewById<TextView>(R.id.tvResIncidencias).text =
            lista.sumOf { DatosReportes.incidenciasDe(it.eventoId, incidencias) }.toString()
        findViewById<TextView>(R.id.tvHistorialVacio).visibility =
            if (lista.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_admin, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuAdmin(item) || super.onOptionsItemSelected(item)
}
