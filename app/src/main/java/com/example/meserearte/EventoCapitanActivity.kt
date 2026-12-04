package com.example.meserearte

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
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

    private var evento: Evento? = null
    private var propios = listOf<Evento>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_evento_capitan)
        findViewById<View>(R.id.eventoCapitanRoot).ajustarBarrasDelSistema()
        configurarBarraCapitan(R.id.tabCapEvento)

        findViewById<Button>(R.id.btnCapAsistencias).setOnClickListener {
            abrirSeccionCapitan(AsistenciasActivity::class.java)
        }
        findViewById<Button>(R.id.btnCapAvisos).setOnClickListener {
            abrirSeccionCapitan(NotificacionesEventoActivity::class.java)
        }
        findViewById<Button>(R.id.btnCapComoLlegar).setOnClickListener {
            evento?.let { abrirMapa(it.lugar) }
        }
        // Tocar el nombre permite cambiar de evento si coordina varios
        findViewById<TextView>(R.id.tvCapEventoNombre).setOnClickListener {
            elegirEventoCapitan(propios) { mostrar(it) }
        }
    }

    // El equipo se actualiza al volver de Asistencias
    override fun onResume() {
        super.onResume()
        conEventoCapitan { e, lista ->
            propios = lista
            mostrar(e)
        }
    }

    private fun mostrar(e: Evento) {
        evento = e
        val varios = if (propios.size > 1) "  ▾" else ""
        findViewById<TextView>(R.id.tvCapEventoNombre).text = e.nombre + varios
        findViewById<TextView>(R.id.tvCapEventoFecha).text = e.horario
        findViewById<TextView>(R.id.tvCapEventoLugar).text = e.lugar
        findViewById<TextView>(R.id.tvCapEventoDias).text =
            if (e.finalizado) "Finalizado"
            else Formato.textoDias(Formato.diasHasta(e.inicio)).replaceFirstChar { it.uppercase() }
        findViewById<TextView>(R.id.tvCapUniforme).text = e.uniforme.ifEmpty { "Por confirmar" }
        findViewById<TextView>(R.id.tvCapPuntoReunion).text =
            e.observaciones.ifEmpty { "Sin indicaciones adicionales" }

        // Teléfonos del equipo (el capitán puede leer los integrantes de su sala)
        Repositorio.miembrosDeSala(e.salaId) { rm ->
            val telefonos = rm.getOrDefault(emptyList()).associate { it.uid to it.telefono }
            Repositorio.asistencias(e) { ra ->
                val asistencias = ra.getOrDefault(emptyList()).associateBy { it.uid }
                pintarEquipo(e, asistencias, telefonos)
            }
        }
    }

    private fun pintarEquipo(
        e: Evento,
        asistencias: Map<String, RegistroAsistencia>,
        telefonos: Map<String, String>
    ) {
        val contenedor = findViewById<LinearLayout>(R.id.llEquipo)
        contenedor.removeAllViews()

        for (uid in e.personal.sortedBy { e.nombres[it] ?: "" }) {
            val fila = layoutInflater.inflate(R.layout.item_equipo, contenedor, false)
            val nombre = (e.nombres[uid] ?: "Mesero") + if (uid == e.capitanUid) " (tú)" else ""
            fila.findViewById<TextView>(R.id.tvEquipoNombre).text = nombre
            val registro = asistencias[uid]
            val telefono = telefonos[uid].orEmpty()
            val chip = fila.findViewById<TextView>(R.id.tvEquipoEstado)
            val hora = fila.findViewById<TextView>(R.id.tvEquipoHora)

            if (e.respuestas[uid] == Reglas.RESP_CONFIRMADO) {
                chip.aplicarChipAsistencia(registro?.estado ?: 0)
                hora.text = when {
                    registro == null || registro.hora.isEmpty() -> "Sin hora de llegada"
                    else -> "Llegada: ${registro.hora}"
                } + if (telefono.isNotEmpty()) " · Tel. $telefono" else ""
            } else {
                // Aún no confirma o no está disponible
                chip.aplicarEstado(e.disponibilidadDe(uid) ?: EstadoEvento.PENDIENTE)
                hora.text = if (telefono.isNotEmpty()) "Tel. $telefono" else "Sin teléfono"
            }
            if (telefono.isNotEmpty() && uid != Sesion.uid) {
                fila.setOnClickListener { llamar(telefono) }
            }
            contenedor.addView(fila)
        }

        val confirmados = e.personal.filter { e.respuestas[it] == Reglas.RESP_CONFIRMADO }
        val registrados = confirmados.count { (asistencias[it]?.estado ?: 0) != 0 }
        findViewById<ProgressBar>(R.id.pbEquipo).apply {
            max = confirmados.size.coerceAtLeast(1)
            progress = registrados
        }
        findViewById<TextView>(R.id.tvEquipoProgreso).text =
            "$registrados de ${confirmados.size} meseros confirmados con asistencia registrada"

        // La asistencia solo se habilita el día del evento
        val habilitada = Reglas.asistenciaHabilitada(e.inicio, e.fin, System.currentTimeMillis())
        findViewById<Button>(R.id.btnCapAsistencias).text =
            if (habilitada) "Registrar asistencias" else "Ver asistencias"
    }

    private fun llamar(telefono: String) {
        try {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$telefono")))
        } catch (ex: ActivityNotFoundException) {
            mostrarSnackbar("No hay una aplicación de teléfono")
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_capitan, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuCapitan(item) || super.onOptionsItemSelected(item)
}
