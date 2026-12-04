package com.example.meserearte

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// Vista 16: el capitán envía avisos al equipo de su evento
class NotificacionesEventoActivity : AppCompatActivity() {

    companion object {
        private const val TIPO = "Aviso del capitán"
    }

    private var evento: Evento? = null
    private lateinit var adaptador: AvisoAdapter
    private lateinit var spPlantilla: Spinner
    private lateinit var etMensaje: EditText

    private val plantillas = listOf(
        "Punto de reunión",
        "Llegada del equipo",
        "Cambio de última hora",
        "Recordatorio de uniforme"
    )

    // Último mensaje armado automáticamente (para no pisar lo que el capitán edite)
    private var sugerencia = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_notificaciones_evento)
        findViewById<View>(R.id.notificacionesEventoRoot).ajustarBarrasDelSistema()
        configurarBarraCapitan(R.id.tabCapAvisos)

        spPlantilla = findViewById(R.id.spPlantilla)
        etMensaje = findViewById(R.id.etMensajeCap)

        val adaptadorSpinner = ArrayAdapter(
            this, android.R.layout.simple_spinner_item, plantillas
        )
        adaptadorSpinner.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spPlantilla.adapter = adaptadorSpinner
        spPlantilla.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit

            override fun onItemSelected(
                parent: AdapterView<*>?, view: View?, position: Int, id: Long
            ) {
                rellenarSugerencia(position)
            }
        }

        // Lista de avisos ya enviados
        adaptador = AvisoAdapter { }
        findViewById<RecyclerView>(R.id.rvAvisosCap).apply {
            layoutManager = LinearLayoutManager(this@NotificacionesEventoActivity)
            adapter = adaptador
        }

        findViewById<Button>(R.id.btnEnviarCap).setOnClickListener {
            confirmarEnvio()
        }

        conEventoCapitan { e, _ -> usarEvento(e) }
    }

    private fun usarEvento(e: Evento) {
        evento = e
        findViewById<TextView>(R.id.tvAvisosEvento).text = "${e.nombre} · ${e.fecha}"
        rellenarSugerencia(spPlantilla.selectedItemPosition)
        refrescarLista()
    }

    private fun rellenarSugerencia(posicion: Int) {
        val evento = evento ?: return
        val mensaje = when (posicion) {
            0 -> "Nos reunimos en la entrada de servicio de ${evento.lugar}, " +
                    "45 minutos antes de las ${Formato.hora(evento.inicio)}."
            1 -> "Ya estoy en ${evento.lugar}. Avísenme cuando lleguen."
            2 -> "Cambio de última hora en ${evento.nombre}: "
            else -> "Recuerden el uniforme: ${evento.uniforme.ifEmpty { "el indicado por el administrador" }}."
        }
        if (etMensaje.text.isBlank() || etMensaje.text.toString() == sugerencia) {
            etMensaje.setText(mensaje)
        }
        sugerencia = mensaje
    }

    // Alerta de confirmación antes de enviar
    private fun confirmarEnvio() {
        val evento = evento ?: return
        if (evento.finalizado) { mostrarSnackbar("El evento ya finalizó"); return }
        val mensaje = etMensaje.text.toString().trim()
        if (mensaje.isEmpty()) {
            etMensaje.requestFocus()
            mostrarSnackbar("Escribe el mensaje del aviso")
            return
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("¿Enviar aviso al equipo?")
            .setMessage("Lo recibirán los meseros asignados a ${evento.nombre} (excepto quienes no están disponibles).")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Enviar") { _, _ -> enviar(mensaje) }
            .show()
    }

    // Se guarda un aviso por integrante en Firestore; cada teléfono lo recibe
    // en su bandeja y como notificación del sistema
    private fun enviar(mensaje: String) {
        val evento = evento ?: return
        val plantilla = plantillas[spPlantilla.selectedItemPosition]
        val titulo = "$TIPO: $plantilla"
        val destinatarios = evento.personal
            .filter { evento.respuestas[it] != Reglas.RESP_NO_DISPONIBLE }
            .map { it to (evento.nombres[it] ?: "") }

        Repositorio.enviarNotificaciones(
            evento.salaId, destinatarios, TIPO, evento, titulo, mensaje
        ) { r ->
            r.onSuccess { total ->
                etMensaje.text.clear()
                sugerencia = ""
                refrescarLista()
                mostrarSnackbar(if (total == 0) "No hay otros integrantes en el equipo"
                else "Aviso enviado a $total integrantes")
            }.onFailure { mostrarSnackbar(it.mensaje()) }
        }
    }

    // Historial de avisos enviados (uno por envío, aunque haya un documento por destinatario)
    private fun refrescarLista() {
        val evento = evento ?: return
        Repositorio.enviadas { r ->
            val enviados = r.getOrDefault(emptyList())
                .filter { it.tipo == TIPO && it.eventoId == evento.id }
                .groupBy { Triple(it.titulo, it.mensaje, it.fecha / 60_000) }
                .map { (_, grupo) ->
                    val primero = grupo.first()
                    primero.copy(
                        evento = "${primero.evento} · ${grupo.size} destinatarios",
                        leido = grupo.all { it.leido }
                    )
                }
            adaptador.actualizar(enviados)
            findViewById<TextView>(R.id.tvAvisosCapVacio).visibility =
                if (enviados.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_capitan, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuCapitan(item) || super.onOptionsItemSelected(item)
}
