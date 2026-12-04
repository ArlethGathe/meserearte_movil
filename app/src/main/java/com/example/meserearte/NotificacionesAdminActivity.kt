package com.example.meserearte

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// Vista 7: el administrador envía avisos (a un equipo o a toda la sala),
// consulta las alertas que recibe y el historial de mensajes enviados.
class NotificacionesAdminActivity : AppCompatActivity() {

    private lateinit var spTipo: Spinner
    private lateinit var spEvento: Spinner
    private lateinit var etTitulo: EditText
    private lateinit var etMensaje: EditText
    private lateinit var tvDestinatarios: TextView

    private val tipos = listOf("Recordatorio", "Cambio de horario", "Uniforme actualizado", "Aviso general")
    // null = toda la sala
    private var opcionesEvento = listOf<Evento?>()
    private var miembros = listOf<Mesero>()
    private var recibidos = listOf<Aviso>()

    // Últimos textos armados automáticamente (para no pisar lo que el usuario edite)
    private var sugerenciaTitulo = ""
    private var sugerenciaMensaje = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_notificaciones_admin)
        findViewById<View>(R.id.notificacionesRoot).ajustarBarrasDelSistema()
        configurarBarraAdmin(0)
        pedirPermisoNotificaciones()

        spTipo = findViewById(R.id.spTipo)
        spEvento = findViewById(R.id.spEvento)
        etTitulo = findViewById(R.id.etTitulo)
        etMensaje = findViewById(R.id.etMensaje)
        tvDestinatarios = findViewById(R.id.tvDestinatarios)

        spTipo.adapter = crearAdaptador(tipos)
        val alElegir = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                rellenarSugerencia()
                mostrarDestinatarios()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        spTipo.onItemSelectedListener = alElegir
        spEvento.onItemSelectedListener = alElegir

        findViewById<Button>(R.id.btnEnviar).setOnClickListener { validarYConfirmar() }
        findViewById<Button>(R.id.btnAdminMarcarLeidas).setOnClickListener {
            Repositorio.marcarTodosLeidos(recibidos) { r ->
                r.onSuccess { cargarAvisos(); mostrarSnackbar("Alertas marcadas como leídas") }
                    .onFailure { mostrarSnackbar(it.mensaje()) }
            }
        }

        requerirSesion(Reglas.ROL_ADMIN) { cargar() }
    }

    override fun onResume() {
        super.onResume()
        if (Sesion.usuario != null) cargarAvisos()
    }

    private fun cargar() {
        val salaId = Sesion.salaId
        Repositorio.miembrosDeSala(salaId) { rm -> miembros = rm.getOrDefault(emptyList()); mostrarDestinatarios() }
        Repositorio.eventosDeSala(salaId) { re ->
            val proximos = re.getOrDefault(emptyList()).filter { !it.finalizado }
            opcionesEvento = listOf<Evento?>(null) + proximos
            spEvento.adapter = crearAdaptador(
                listOf("Toda la sala (aviso general)") + proximos.map { "${it.nombre} · ${Formato.fecha(it.inicio)}" }
            )
            val pedido = intent.getStringExtra(EXTRA_EVENTO_ID)
            val i = opcionesEvento.indexOfFirst { it?.id == pedido }
            if (i > 0) spEvento.setSelection(i)
        }
        cargarAvisos()
    }

    private fun cargarAvisos() {
        Repositorio.bandeja { r ->
            recibidos = r.getOrDefault(emptyList())
            val sinLeer = recibidos.count { !it.leido }
            findViewById<TextView>(R.id.tvAvisosAdminTitulo).text =
                if (sinLeer == 0) "Alertas recibidas" else "Alertas recibidas ($sinLeer sin leer)"
            llenarAvisos(findViewById(R.id.llAvisosAdmin), recibidos.take(30)) { aviso -> abrirAviso(aviso) }
            findViewById<View>(R.id.tvAvisosAdminVacio).visibility =
                if (recibidos.isEmpty()) View.VISIBLE else View.GONE
        }
        Repositorio.enviadas { r ->
            // Un documento por destinatario: se agrupan por envío
            val envios = r.getOrDefault(emptyList())
                .groupBy { Triple(it.titulo, it.mensaje, it.fecha / 60_000) }
                .map { (_, g) ->
                    val p = g.first()
                    val leidos = g.count { it.leido }
                    p.copy(evento = listOf(p.evento, "${g.size} destinatarios, $leidos leídos")
                        .filter { it.isNotEmpty() }.joinToString(" · "), leido = true)
                }
            llenarAvisos(findViewById<LinearLayout>(R.id.llEnviadosAdmin), envios.take(30))
            findViewById<View>(R.id.tvEnviadosAdminVacio).visibility =
                if (envios.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun abrirAviso(aviso: Aviso) {
        if (!aviso.leido) Repositorio.marcarLeido(aviso) { cargarAvisos() }
        if (aviso.eventoId.isNotEmpty() && DatosEventos.buscar(aviso.eventoId) != null) {
            val intent = Intent(this, EventoDetalleActivity::class.java)
            intent.putExtra(EXTRA_EVENTO_ID, aviso.eventoId)
            intent.putExtra(EventoDetalleActivity.EXTRA_ASIGNAR, aviso.tipo == "Capitán requerido")
            startActivity(intent)
        } else {
            MaterialAlertDialogBuilder(this)
                .setTitle(aviso.titulo)
                .setMessage("${aviso.mensaje}\n\n${aviso.remitente} · ${Formato.fechaHora(aviso.fecha)}")
                .setPositiveButton("Cerrar", null)
                .show()
        }
    }

    private fun eventoElegido(): Evento? = opcionesEvento.getOrNull(spEvento.selectedItemPosition)

    private fun destinatarios(): List<Pair<String, String>> {
        val evento = eventoElegido()
        return if (evento == null) {
            miembros.filter { it.activo }.map { it.uid to it.nombreCompleto }
        } else {
            evento.personal.filter { evento.respuestas[it] != Reglas.RESP_NO_DISPONIBLE }
                .map { it to (evento.nombres[it] ?: "") }
        }
    }

    private fun mostrarDestinatarios() {
        val evento = eventoElegido()
        val n = destinatarios().size
        tvDestinatarios.text = if (evento == null) "Todos los meseros activos de la sala ($n)"
        else "Equipo de ${evento.nombre} ($n meseros)"
    }

    // Arma un título y un mensaje según el tipo de aviso y el evento elegidos
    private fun rellenarSugerencia() {
        val evento = eventoElegido()
        val (titulo, mensaje) = if (evento == null) {
            Pair("Aviso para el equipo", "")
        } else when (spTipo.selectedItemPosition) {
            0 -> Pair(
                "Recordatorio: ${evento.nombre}",
                "Presentarse 45 minutos antes de ${evento.nombre} (${evento.fecha}) en ${evento.lugar}."
            )
            1 -> Pair(
                "Cambio de horario: ${evento.nombre}",
                "El horario de ${evento.nombre} es ${evento.horario}. Lugar: ${evento.lugar}."
            )
            2 -> Pair(
                "Uniforme actualizado: ${evento.nombre}",
                "Uniforme para ${evento.nombre}: ${evento.uniforme.ifEmpty { "por confirmar" }}."
            )
            else -> Pair("Aviso: ${evento.nombre}", "")
        }
        if (etTitulo.text.isBlank() || etTitulo.text.toString() == sugerenciaTitulo) etTitulo.setText(titulo)
        if (etMensaje.text.isBlank() || etMensaje.text.toString() == sugerenciaMensaje) etMensaje.setText(mensaje)
        sugerenciaTitulo = titulo
        sugerenciaMensaje = mensaje
    }

    private fun crearAdaptador(opciones: List<String>): ArrayAdapter<String> {
        val adaptador = ArrayAdapter(this, android.R.layout.simple_spinner_item, opciones)
        adaptador.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        return adaptador
    }

    private fun validarYConfirmar() {
        val titulo = etTitulo.text.toString().trim()
        val mensaje = etMensaje.text.toString().trim()
        if (titulo.isEmpty()) { etTitulo.requestFocus(); mostrarSnackbar("Escribe un título para el aviso"); return }
        if (mensaje.isEmpty()) { etMensaje.requestFocus(); mostrarSnackbar("Escribe el mensaje del aviso"); return }
        val lista = destinatarios()
        if (lista.isEmpty()) { mostrarSnackbar("No hay destinatarios para este aviso"); return }

        MaterialAlertDialogBuilder(this)
            .setTitle("¿Enviar notificación?")
            .setMessage("Se enviará a ${lista.size} meseros. Les llegará a sus teléfonos y quedará en su bandeja.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Enviar") { _, _ -> enviar(titulo, mensaje, lista) }
            .show()
    }

    private fun enviar(titulo: String, mensaje: String, lista: List<Pair<String, String>>) {
        val tipo = spTipo.selectedItem.toString()
        Repositorio.enviarNotificaciones(Sesion.salaId, lista, tipo, eventoElegido(), titulo, mensaje) { r ->
            r.onSuccess { total ->
                etTitulo.text.clear()
                etMensaje.text.clear()
                sugerenciaTitulo = ""; sugerenciaMensaje = ""
                cargarAvisos()
                if (NotificationManagerCompat.from(this).areNotificationsEnabled()) {
                    mostrarSnackbar("Notificación enviada a $total meseros")
                } else {
                    mostrarSnackbar("Enviada a $total meseros. Activa tus notificaciones para recibir alertas",
                        "Ajustes") { abrirAjustesDeNotificaciones() }
                }
            }.onFailure { mostrarSnackbar(it.mensaje()) }
        }
    }

    private fun abrirAjustesDeNotificaciones() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:$packageName"))
        }
        startActivity(intent)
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
