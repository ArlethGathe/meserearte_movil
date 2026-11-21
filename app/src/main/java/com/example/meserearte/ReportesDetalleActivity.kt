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

// Vista 8: reportes de asistencia, incidencias y uniformes
class ReportesDetalleActivity : AppCompatActivity() {

    private var seccion = R.id.chipRepAsistencia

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
            mostrarDialogoIncidencia("Administrador") { mostrar() }
        }

        mostrar()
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
                llenarIncidencias(contenedor, DatosReportes.incidencias)
                if (DatosReportes.incidencias.isEmpty()) vacio.visibility = View.VISIBLE
            }
            R.id.chipRepUniformes -> {
                subtitulo.text = "Cumplimiento del uniforme por evento"
                for (u in DatosReportes.uniformes) {
                    val porcentaje = Math.round(u.completos * 100f / u.total)
                    agregarFila(
                        contenedor, u.evento, u.requerido,
                        "${u.completos} de ${u.total} con uniforme completo ($porcentaje%)",
                        porcentaje
                    )
                }
            }
            else -> {
                subtitulo.text = "Asistencia por mesero"
                for (m in DatosReportes.resumenMeseros) {
                    val total = m.asistencias + m.retardos + m.inasistencias
                    val porcentaje = Math.round(m.asistencias * 100f / total)
                    agregarFila(
                        contenedor, m.nombre,
                        "${m.asistencias} asistencias · ${m.retardos} retardos · " +
                                "${m.inasistencias} inasistencias",
                        "Asistencia puntual: $porcentaje%",
                        porcentaje
                    )
                }
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_admin, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuAdmin(item) || super.onOptionsItemSelected(item)
}
