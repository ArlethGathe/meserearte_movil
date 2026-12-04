package com.example.meserearte

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class PanelAdminActivity : AppCompatActivity() {

    private var codigoSala = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_panel_admin)
        findViewById<View>(R.id.panelAdminRoot).ajustarBarrasDelSistema()

        configurarBarraAdmin(R.id.tabInicio)
        pedirPermisoNotificaciones()
        requerirSesion(Reglas.ROL_ADMIN) { usuario ->
            findViewById<TextView>(R.id.tvBienvenidaAdmin).text =
                "Bienvenido, ${usuario.nombre}. Resumen de tu sala"
        }

        findViewById<View>(R.id.cardNotificaciones).setOnClickListener {
            abrirSeccionAdmin(NotificacionesAdminActivity::class.java)
        }
        findViewById<View>(R.id.cardAsignaciones).setOnClickListener {
            abrirSeccionAdmin(AsignacionesActivity::class.java)
        }
        findViewById<View>(R.id.tvAlertaCapitan).setOnClickListener {
            abrirSeccionAdmin(AsignacionesActivity::class.java)
        }
        findViewById<TextView>(R.id.tvCodigoSalaPanel).setOnClickListener {
            if (codigoSala.isNotEmpty()) {
                compartirTexto("Código de sala MesereArte",
                    "Únete a mi sala en MesereArte con el código: $codigoSala")
            }
        }
    }

    // Los indicadores se recalculan cada vez que el administrador regresa
    override fun onResume() {
        super.onResume()
        requerirSesion(Reglas.ROL_ADMIN) { usuario -> cargar(usuario.salaId) }
    }

    private fun cargar(salaId: String) {
        Repositorio.obtenerSala(salaId) { r ->
            r.onSuccess { sala ->
                codigoSala = sala.codigo
                findViewById<TextView>(R.id.tvCodigoSalaPanel).text =
                    "${sala.nombre} · Código: ${sala.codigo} (toca para compartir)"
            }
        }
        Repositorio.eventosDeSala(salaId) { r ->
            r.onSuccess { mostrarEventos(it) }
                .onFailure { mostrarSnackbar(it.mensaje()) }
        }
        Repositorio.miembrosDeSala(salaId) { r ->
            r.onSuccess { lista ->
                findViewById<TextView>(R.id.tvIndMeserosActivos).text =
                    lista.count { it.activo }.toString()
            }
        }
        Repositorio.bandeja { r ->
            r.onSuccess { avisos ->
                findViewById<TextView>(R.id.tvIndNotificaciones).text =
                    avisos.count { !it.leido }.toString()
            }
        }
    }

    private fun mostrarEventos(eventos: List<Evento>) {
        val proximos = eventos.filter { !it.finalizado }

        findViewById<TextView>(R.id.tvIndEventosProximos).text = proximos.size.toString()

        // Respuestas pendientes de todos los eventos próximos
        val respuestas = proximos.flatMap { e -> e.personal.map { e.respuestas[it] } }
        val confirmadas = respuestas.count { it == Reglas.RESP_CONFIRMADO }
        val noDisponibles = respuestas.count { it == Reglas.RESP_NO_DISPONIBLE }
        val pendientes = respuestas.size - confirmadas - noDisponibles
        // Eventos que aún necesitan personal o capitán
        val sinEquipo = proximos.count { it.personal.isEmpty() || it.capitanUid.isEmpty() }

        findViewById<TextView>(R.id.tvIndAsignPendientes).text = (pendientes + sinEquipo).toString()
        findViewById<TextView>(R.id.tvResConfirmadas).text = "$confirmadas confirmadas"
        findViewById<TextView>(R.id.tvResPendientes).text = "$pendientes pendientes"
        findViewById<TextView>(R.id.tvResNoDisponibles).text = "$noDisponibles no disponibles"

        // Regla 7: alerta cuando un capitán dejó de estar disponible
        val sinCapitan = proximos.filter { it.requiereCapitan }
        val alerta = findViewById<TextView>(R.id.tvAlertaCapitan)
        if (sinCapitan.isEmpty()) {
            alerta.visibility = View.GONE
        } else {
            alerta.visibility = View.VISIBLE
            alerta.text = "Asigna un nuevo capitán: " + sinCapitan.joinToString { it.nombre }
        }

        val contenedor = findViewById<LinearLayout>(R.id.llProximosEventos)
        contenedor.removeAllViews()
        for (e in proximos.take(4)) {
            val estado = if (e.requiereCapitan) EstadoEvento.SIN_CAPITAN else e.estado
            agregarFila(
                contenedor, e.nombre, e.fecha, "${e.lugar} · ${e.meseros} meseros",
                null, estado.texto, estado.fondo, estado.colorTexto
            )
        }
        findViewById<View>(R.id.tvSinProximos).visibility =
            if (proximos.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_admin, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return if (manejarMenuAdmin(item)) true
        else super.onOptionsItemSelected(item)
    }
}
