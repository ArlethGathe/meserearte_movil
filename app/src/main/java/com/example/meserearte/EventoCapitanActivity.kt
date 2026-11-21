package com.example.meserearte

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// Vista 14: el capitán consulta su evento y a su equipo
class EventoCapitanActivity : AppCompatActivity() {

    private lateinit var evento: Evento

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_evento_capitan)
        findViewById<View>(R.id.eventoCapitanRoot).ajustarBarrasDelSistema()
        configurarBarraCapitan(R.id.tabCapEvento)

        evento = DatosEventos.proximoDelMesero() ?: DatosEventos.lista.first()

        findViewById<TextView>(R.id.tvCapEventoNombre).text = evento.nombre
        findViewById<TextView>(R.id.tvCapEventoFecha).text = evento.fecha
        findViewById<TextView>(R.id.tvCapEventoLugar).text = evento.lugar
        findViewById<TextView>(R.id.tvCapEventoDias).text =
            Formato.textoDias(Formato.diasHasta(evento.inicio))
                .replaceFirstChar { it.uppercase() }

        findViewById<Button>(R.id.btnCapAsistencias).setOnClickListener {
            abrirSeccionCapitan(AsistenciasActivity::class.java)
        }
        findViewById<Button>(R.id.btnCapAvisos).setOnClickListener {
            abrirSeccionCapitan(NotificacionesEventoActivity::class.java)
        }
        findViewById<Button>(R.id.btnCapComoLlegar).setOnClickListener {
            abrirMapa(evento.lugar)
        }
    }

    // El estado del equipo se actualiza al volver de Asistencias
    override fun onResume() {
        super.onResume()
        val contenedor = findViewById<LinearLayout>(R.id.llEquipo)
        contenedor.removeAllViews()

        val equipo = DatosAsistencias.lista
        for (registro in equipo) {
            val fila = layoutInflater.inflate(R.layout.item_equipo, contenedor, false)
            fila.findViewById<TextView>(R.id.tvEquipoNombre).text = registro.nombre
            fila.findViewById<TextView>(R.id.tvEquipoHora).text =
                if (registro.hora.isEmpty()) "Sin hora de llegada"
                else "Llegada: ${registro.hora}"
            fila.findViewById<TextView>(R.id.tvEquipoEstado)
                .aplicarChipAsistencia(registro.estado)
            contenedor.addView(fila)
        }

        val registrados = equipo.count { it.estado != 0 }
        findViewById<ProgressBar>(R.id.pbEquipo).apply {
            max = equipo.size
            progress = registrados
        }
        findViewById<TextView>(R.id.tvEquipoProgreso).text =
            "$registrados de ${equipo.size} meseros con asistencia registrada"
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_capitan, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuCapitan(item) || super.onOptionsItemSelected(item)
}
