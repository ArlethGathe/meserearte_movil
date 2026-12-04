package com.example.meserearte

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// Vista 10: detalle de un evento asignado al mesero (datos reales de Firestore)
class EventosAsignadosActivity : AppCompatActivity() {

    private var evento: Evento? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_eventos_asignados)
        findViewById<View>(R.id.eventosAsignadosRoot).ajustarBarrasDelSistema()
        configurarBarraMesero(R.id.tabMisEventos)

        findViewById<Button>(R.id.btnComoLlegar).setOnClickListener {
            evento?.let { abrirMapa(it.lugar) }
        }
        findViewById<Button>(R.id.btnCompartir).setOnClickListener { compartirEvento() }
        findViewById<Button>(R.id.btnMisEventosLista).setOnClickListener { elegirEvento() }

        requerirSesion(Reglas.ROL_MESERO) { cargar() }
    }

    private fun cargar() {
        Repositorio.misEventos { r ->
            r.onFailure { mostrarSnackbar(it.mensaje()) }
            r.onSuccess { lista ->
                sincronizarWidget()
                val pedido = intent.getStringExtra(EXTRA_EVENTO_ID)
                val elegido = lista.firstOrNull { it.id == pedido }
                    ?: DatosEventos.proximoDelMesero()
                    ?: lista.lastOrNull()
                if (elegido == null) mostrarVacio()
                else {
                    if (pedido != null && lista.none { it.id == pedido }) {
                        mostrarSnackbar("Ya no estás asignado a ese evento")
                    }
                    mostrar(elegido)
                }
            }
        }
    }

    private fun mostrarVacio() {
        findViewById<TextView>(R.id.tvEventoNombre).text = "Sin eventos asignados"
        findViewById<TextView>(R.id.tvEventoFecha).text = "Cuando el administrador te asigne un evento aparecerá aquí."
        findViewById<TextView>(R.id.tvEventoLugar).text = ""
        findViewById<View>(R.id.tvEventoEstado).visibility = View.GONE
        findViewById<Button>(R.id.btnComoLlegar).isEnabled = false
        findViewById<Button>(R.id.btnCompartir).isEnabled = false
    }

    private fun mostrar(e: Evento) {
        evento = e
        findViewById<TextView>(R.id.tvEventoNombre).text = e.nombre
        findViewById<TextView>(R.id.tvEventoFecha).text = e.horario
        findViewById<TextView>(R.id.tvEventoLugar).text = e.lugar
        val estado = findViewById<TextView>(R.id.tvEventoEstado)
        estado.visibility = View.VISIBLE
        // Etiqueta: respuesta del mesero, o «Finalizado» si el evento ya pasó
        estado.aplicarEstado(if (e.finalizado) EstadoEvento.FINALIZADO
        else e.disponibilidad ?: EstadoEvento.PENDIENTE)

        findViewById<TextView>(R.id.tvEventoRol).text =
            if (e.capitanUid == Sesion.uid) "Rol: Capitán del evento" else "Rol: Mesero"
        findViewById<TextView>(R.id.tvEventoUniforme).text = e.uniforme.ifEmpty { "Por confirmar" }
        findViewById<TextView>(R.id.tvEventoIndicaciones).text =
            e.observaciones.ifEmpty { "Sin indicaciones adicionales" }
        findViewById<TextView>(R.id.tvEventoCapitan).text =
            e.capitanNombre.ifEmpty { "Por asignar" }
        findViewById<Button>(R.id.btnComoLlegar).isEnabled = true
        findViewById<Button>(R.id.btnCompartir).isEnabled = true
    }

    // Lista de todos los eventos del mesero: próximos y finalizados (historial)
    private fun elegirEvento() {
        val lista = DatosEventos.asignadosAlMesero()
        if (lista.isEmpty()) { mostrarSnackbar("Aún no tienes eventos asignados"); return }
        val ordenados = lista.filter { !it.finalizado } + lista.filter { it.finalizado }.reversed()
        val etiquetas = ordenados.map { e ->
            val estado = when {
                e.finalizado -> "Finalizado"
                else -> e.respuestas[Sesion.uid] ?: Reglas.RESP_PENDIENTE
            }
            val capitan = if (e.capitanUid == Sesion.uid) " · Capitán" else ""
            "${e.nombre}\n${Formato.fecha(e.inicio)} · $estado$capitan"
        }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("Mis eventos (${lista.count { it.finalizado }} en historial)")
            .setItems(etiquetas) { _, i -> mostrar(ordenados[i]) }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    // Intent implícito: compartir el resumen del evento como texto plano
    private fun compartirEvento() {
        val e = evento ?: return
        val resumen = "Evento: ${e.nombre}\n" +
                "Fecha: ${e.horario}\n" +
                "Lugar: ${e.lugar}\n" +
                "Uniforme: ${e.uniforme.ifEmpty { "Por confirmar" }}\n" +
                "Indicaciones: ${e.observaciones.ifEmpty { "—" }}\n" +
                "Capitán: ${e.capitanNombre.ifEmpty { "Por asignar" }}"
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_SUBJECT, "Evento: ${e.nombre}")
        intent.putExtra(Intent.EXTRA_TEXT, resumen)
        try {
            startActivity(Intent.createChooser(intent, "Compartir evento"))
        } catch (ex: ActivityNotFoundException) {
            mostrarSnackbar("No hay una aplicación para compartir el evento")
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_mesero, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return if (manejarMenuMesero(item)) true
        else super.onOptionsItemSelected(item)
    }
}
