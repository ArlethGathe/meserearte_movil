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

// Vista 17: historial de los eventos que coordinó el capitán
class ReportesCapitanActivity : AppCompatActivity() {

    private var filtro = R.id.chipCapTodos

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
            mostrarDialogoIncidencia(CAPITAN_DEMO) { mostrar() }
        }

        findViewById<Button>(R.id.btnCompartirReporteCap).setOnClickListener {
            compartirTexto(
                "Reporte del capitán · MesereArte",
                DatosReportes.resumenTexto(
                    "Reporte del capitán $CAPITAN_DEMO · MesereArte", filtrados()
                )
            )
        }

        mostrar()
    }

    private fun filtrados(): List<HistorialEvento> =
        DatosReportes.historial
            .filter { it.capitan == CAPITAN_DEMO }
            .filter {
                filtro != R.id.chipCapConIncid || DatosReportes.incidenciasDe(it.nombre) > 0
            }

    private fun mostrar() {
        val lista = filtrados()
        llenarHistorial(findViewById<LinearLayout>(R.id.llHistorialCap), lista)

        val propias = DatosReportes.incidencias.filter { it.reportadaPor == CAPITAN_DEMO }
        llenarIncidencias(findViewById<LinearLayout>(R.id.llIncidenciasCap), propias)

        findViewById<TextView>(R.id.tvCapResEventos).text = lista.size.toString()
        findViewById<TextView>(R.id.tvCapResAsistencia).text =
            "${DatosReportes.asistenciaPromedio(lista)}%"
        findViewById<TextView>(R.id.tvCapResIncidencias).text = propias.size.toString()

        findViewById<TextView>(R.id.tvCapHistorialVacio).visibility =
            if (lista.isEmpty()) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.tvCapIncidenciasVacio).visibility =
            if (propias.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_capitan, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuCapitan(item) || super.onOptionsItemSelected(item)
}
