package com.example.meserearte

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// Detalle de un evento para el administrador: datos, asignación de personal
// y capitán, y seguimiento de asistencias, incidencias y reporte final.
class EventoDetalleActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ASIGNAR = "abrir_asignacion"
    }

    private var evento: Evento? = null
    private var abrirAsignacion = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_evento_detalle)
        findViewById<View>(R.id.eventoDetalleRoot).ajustarBarrasDelSistema()
        configurarBarraAdmin(R.id.tabEventos)
        abrirAsignacion = intent.getBooleanExtra(EXTRA_ASIGNAR, false)

        findViewById<Button>(R.id.btnDetMapa).setOnClickListener {
            evento?.let { abrirMapa(it.lugar) }
        }
        findViewById<Button>(R.id.btnDetEditar).setOnClickListener {
            evento?.let { e -> mostrarDialogoEvento(e) { mostrar(it) } }
        }
        findViewById<Button>(R.id.btnDetCompartir).setOnClickListener {
            evento?.let { compartirTexto("Evento: ${it.nombre}", resumenEvento(it)) }
        }
        findViewById<Button>(R.id.btnDetAsignar).setOnClickListener { elegirPersonal() }
        findViewById<Button>(R.id.btnDetAviso).setOnClickListener {
            val e = evento ?: return@setOnClickListener
            val intent = Intent(this, NotificacionesAdminActivity::class.java)
            intent.putExtra(EXTRA_EVENTO_ID, e.id)
            startActivity(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        requerirSesion(Reglas.ROL_ADMIN) { cargar() }
    }

    private fun cargar() {
        val id = intent.getStringExtra(EXTRA_EVENTO_ID) ?: run { finish(); return }
        Repositorio.obtenerEvento(Sesion.salaId, id) { r ->
            r.onSuccess {
                mostrar(it)
                if (abrirAsignacion && !it.finalizado) {
                    abrirAsignacion = false
                    if (it.personal.isEmpty() || it.capitanUid.isEmpty()) elegirPersonal()
                }
            }.onFailure {
                mostrarSnackbar(it.mensaje())
            }
        }
    }

    private fun mostrar(e: Evento) {
        evento = e
        findViewById<TextView>(R.id.tvDetNombre).text = e.nombre
        val estado = if (e.requiereCapitan && !e.finalizado) EstadoEvento.SIN_CAPITAN else e.estado
        findViewById<TextView>(R.id.tvDetEstado).aplicarEstado(estado)
        findViewById<View>(R.id.tvDetAlerta).visibility =
            if (e.requiereCapitan && !e.finalizado) View.VISIBLE else View.GONE

        findViewById<TextView>(R.id.tvDetDatos).text = buildString {
            append("Tipo: ${e.tipo.ifEmpty { "—" }}\n")
            append("Horario: ${e.horario}\n")
            append("Lugar: ${e.lugar}\n")
            append("Invitados: ${e.invitados} · Meseros requeridos: ${e.requeridos}\n")
            append("Uniforme: ${e.uniforme.ifEmpty { "—" }}\n")
            append("Observaciones: ${e.observaciones.ifEmpty { "—" }}")
        }

        findViewById<TextView>(R.id.tvDetCapitan).text = when {
            e.personal.isEmpty() -> "Aún no hay personal asignado"
            e.capitanUid.isEmpty() -> "Capitán: sin asignar"
            else -> "Capitán: ${e.capitanNombre} · ${e.meseros} meseros" +
                    if (e.requeridos > 0) " de ${e.requeridos} requeridos" else ""
        }

        val equipo = findViewById<LinearLayout>(R.id.llDetEquipo)
        equipo.removeAllViews()
        for (uid in e.personal.sortedBy { e.nombres[it] ?: "" }) {
            val disp = e.disponibilidadDe(uid) ?: EstadoEvento.PENDIENTE
            agregarFila(
                equipo,
                e.nombres[uid] ?: "Mesero",
                if (uid == e.capitanUid) "Capitán del evento" else "Mesero",
                "",
                null, disp.texto, disp.fondo, disp.colorTexto
            )
        }

        val editable = !e.finalizado
        findViewById<Button>(R.id.btnDetAsignar).isEnabled = editable
        findViewById<Button>(R.id.btnDetEditar).isEnabled = editable
        findViewById<Button>(R.id.btnDetAviso).isEnabled = e.personal.isNotEmpty()

        cargarSeguimiento(e)
    }

    private fun cargarSeguimiento(e: Evento) {
        val texto = findViewById<TextView>(R.id.tvDetSeguimiento)
        Repositorio.asistencias(e) { ra ->
            val registros = ra.getOrDefault(emptyList())
            Repositorio.obtenerReporte(e) { rr ->
                val reporte = rr.getOrNull()
                Repositorio.incidenciasDeSala(e.salaId) { ri ->
                    val incidencias = ri.getOrDefault(emptyList()).filter { it.eventoId == e.id }
                    texto.text = buildString {
                        val registrados = registros.count { it.estado != 0 }
                        append("Asistencia registrada: $registrados de ${registros.size}\n")
                        append("Asistencias: ${registros.count { it.estado == 1 }} · ")
                        append("Retardos: ${registros.count { it.estado == 2 }} · ")
                        append("Inasistencias: ${registros.count { it.estado == 3 }}\n")
                        append("Incidencias: ${incidencias.size}\n")
                        incidencias.forEach { append("  • ${it.mesero}: ${it.descripcion} (${it.gravedad})\n") }
                        append("Reporte final: ")
                        append(when {
                            reporte == null -> "pendiente"
                            reporte.enviadoFinal -> "enviado por ${reporte.capitanNombre}"
                            else -> "borrador del capitán"
                        })
                        if (reporte != null && reporte.evaluaciones.isNotEmpty()) {
                            append("\n\nEvaluaciones (desempeño/puntualidad/actitud):")
                            reporte.evaluaciones.values.forEach {
                                append("\n  • ${it.nombre}: ${it.desempeno}/${it.puntualidad}/${it.actitud}")
                                if (!it.uniforme) append(" · uniforme incompleto")
                            }
                        }
                        if (reporte != null && reporte.comentarios.isNotEmpty()) {
                            append("\n\nComentarios: ${reporte.comentarios}")
                        }
                    }
                }
            }
        }
    }

    // Paso 1: elegir meseros activos de la sala
    private fun elegirPersonal() {
        val e = evento ?: return
        Repositorio.miembrosDeSala(e.salaId) { r ->
            r.onFailure { mostrarSnackbar(it.mensaje()) }
            r.onSuccess { todos ->
                // Activos, más los ya asignados aunque hayan sido desactivados (para poder quitarlos)
                val opciones = todos.filter { it.activo || it.uid in e.personal }
                if (opciones.isEmpty()) {
                    mostrarSnackbar("No hay meseros activos. Comparte el código de tu sala.")
                    return@onSuccess
                }
                val etiquetas = opciones.map { m ->
                    val resp = e.respuestas[m.uid]
                    when {
                        !m.activo -> "${m.nombreCompleto} (inactivo)"
                        resp == Reglas.RESP_NO_DISPONIBLE -> "${m.nombreCompleto} (no disponible)"
                        else -> m.nombreCompleto
                    }
                }.toTypedArray()
                val marcados = opciones.map { it.uid in e.personal }.toBooleanArray()
                val titulo = if (e.requeridos > 0) "Meseros (se requieren ${e.requeridos})"
                else "Selecciona los meseros"

                MaterialAlertDialogBuilder(this)
                    .setTitle(titulo)
                    .setMultiChoiceItems(etiquetas, marcados) { _, i, valor -> marcados[i] = valor }
                    .setNegativeButton("Cancelar", null)
                    .setNeutralButton("Quitar a todos") { _, _ -> guardarAsignacion(emptyList(), "") }
                    .setPositiveButton("Siguiente") { _, _ ->
                        val elegidos = opciones.filterIndexed { i, _ -> marcados[i] }
                        if (elegidos.isEmpty()) guardarAsignacion(emptyList(), "")
                        else elegirCapitan(elegidos)
                    }
                    .show()
            }
        }
    }

    // Paso 2: el capitán debe pertenecer al equipo elegido (reglas 1 y 2)
    private fun elegirCapitan(elegidos: List<Mesero>) {
        val e = evento ?: return
        val candidatos = elegidos.filter { e.respuestas[it.uid] != Reglas.RESP_NO_DISPONIBLE && it.activo }
        if (candidatos.isEmpty()) {
            mostrarSnackbar("Ningún mesero elegido puede ser capitán (no disponibles o inactivos)")
            return
        }
        var elegido = candidatos.indexOfFirst { it.uid == e.capitanUid }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle("Elige al capitán")
            .setSingleChoiceItems(candidatos.map { it.nombreCompleto }.toTypedArray(), elegido) { _, i ->
                elegido = i
            }
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar") { _, _ -> guardarAsignacion(elegidos, candidatos[elegido].uid) }
            .show()
    }

    private fun guardarAsignacion(elegidos: List<Mesero>, capitanUid: String) {
        val e = evento ?: return
        Repositorio.asignarPersonal(e, elegidos, capitanUid) { r ->
            r.onSuccess {
                mostrar(it)
                mostrarSnackbar(if (elegidos.isEmpty()) "Se retiró al personal del evento"
                else "Equipo asignado. Se notificó a los meseros")
            }.onFailure { mostrarSnackbar(it.mensaje()) }
        }
    }

    private fun resumenEvento(e: Evento): String = buildString {
        append("Evento: ${e.nombre}\n")
        append("Fecha: ${e.horario}\n")
        append("Lugar: ${e.lugar}\n")
        if (e.uniforme.isNotEmpty()) append("Uniforme: ${e.uniforme}\n")
        if (e.observaciones.isNotEmpty()) append("Indicaciones: ${e.observaciones}\n")
        if (e.capitanNombre.isNotEmpty()) append("Capitán: ${e.capitanNombre}\n")
        append("Ubicación: https://www.google.com/maps/search/?api=1&query=${android.net.Uri.encode(e.lugar)}")
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_admin, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuAdmin(item) || super.onOptionsItemSelected(item)
}
