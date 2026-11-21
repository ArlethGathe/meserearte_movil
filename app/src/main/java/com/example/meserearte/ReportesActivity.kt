package com.example.meserearte

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.chip.ChipGroup

// Vista 6: historial de eventos realizados con sus estadísticas
class ReportesActivity : AppCompatActivity() {

    private var texto = ""
    private var filtro = R.id.chipHistTodos

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reportes)
        findViewById<View>(R.id.reportesRoot).ajustarBarrasDelSistema()
        configurarBarraAdmin(R.id.tabReportes)

        // La búsqueda y los chips se combinan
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
                DatosReportes.resumenTexto("Resumen de eventos · MesereArte", filtrados())
            )
        }
    }

    // Se actualiza al volver por si se registró una incidencia nueva
    override fun onResume() {
        super.onResume()
        mostrar()
    }

    private fun filtrados(): List<HistorialEvento> =
        DatosReportes.historial.filter { evento ->
            val incidencias = DatosReportes.incidenciasDe(evento.nombre)
            evento.nombre.contains(texto.trim(), ignoreCase = true) && when (filtro) {
                R.id.chipHistConIncid -> incidencias > 0
                R.id.chipHistSinIncid -> incidencias == 0
                else -> true
            }
        }

    private fun mostrar() {
        val lista = filtrados()
        llenarHistorial(findViewById<LinearLayout>(R.id.llHistorial), lista)

        findViewById<TextView>(R.id.tvResEventos).text = lista.size.toString()
        findViewById<TextView>(R.id.tvResAsistencia).text =
            "${DatosReportes.asistenciaPromedio(lista)}%"
        findViewById<TextView>(R.id.tvResIncidencias).text =
            lista.sumOf { DatosReportes.incidenciasDe(it.nombre) }.toString()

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
