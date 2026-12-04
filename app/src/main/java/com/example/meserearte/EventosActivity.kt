package com.example.meserearte

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Calendar

// Vista 4: gestión de eventos del administrador.
// AsignacionesActivity reutiliza esta pantalla en modo «asignaciones».
open class EventosActivity : AppCompatActivity() {

    protected open val modoAsignaciones = false

    private lateinit var contenedor: LinearLayout
    private lateinit var tvSinResultados: TextView
    private lateinit var etBuscar: EditText
    private var filtro = R.id.chipEvTodos
    private var eventos = listOf<Evento>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_eventos)
        findViewById<View>(R.id.eventosRoot).ajustarBarrasDelSistema()
        configurarBarraAdmin(if (modoAsignaciones) R.id.tabAsignaciones else R.id.tabEventos)

        contenedor = findViewById(R.id.llEventos)
        tvSinResultados = findViewById(R.id.tvSinResultados)
        etBuscar = findViewById(R.id.etBuscar)

        val botonNuevo = findViewById<Button>(R.id.btnNuevoEvento)
        val chips = findViewById<ChipGroup>(R.id.chipFiltroEventos)
        if (modoAsignaciones) {
            findViewById<TextView>(R.id.tvEventosTitulo).text = "Asignaciones"
            findViewById<TextView>(R.id.tvEventosSubtitulo).text =
                "Asigna meseros y un capitán a cada evento próximo"
            botonNuevo.visibility = View.GONE
            chips.visibility = View.GONE
        }

        etBuscar.doAfterTextChanged { mostrar() }
        chips.setOnCheckedStateChangeListener { _, ids ->
            filtro = ids.firstOrNull() ?: R.id.chipEvTodos
            mostrar()
        }
        botonNuevo.setOnClickListener { mostrarDialogoEvento(null) { cargar() } }
    }

    override fun onResume() {
        super.onResume()
        requerirSesion(Reglas.ROL_ADMIN) { cargar() }
    }

    private fun cargar() {
        Repositorio.eventosDeSala(Sesion.salaId) { r ->
            r.onSuccess { eventos = it; mostrar() }
                .onFailure { mostrarSnackbar(it.mensaje()) }
        }
    }

    private fun mostrar() {
        val busqueda = etBuscar.text.toString().trim()
        val visibles = eventos.filter { e ->
            val texto = e.nombre.contains(busqueda, true) || e.lugar.contains(busqueda, true) ||
                    e.tipo.contains(busqueda, true)
            val porEstado = if (modoAsignaciones) !e.finalizado else when (filtro) {
                R.id.chipEvProgramados -> e.estado == EstadoEvento.PROGRAMADO
                R.id.chipEvConfirmados -> e.estado == EstadoEvento.CONFIRMADA
                R.id.chipEvFinalizados -> e.estado == EstadoEvento.FINALIZADO
                else -> true
            }
            texto && porEstado
        }.let { lista ->
            // Los finalizados se muestran del más reciente al más antiguo
            if (filtro == R.id.chipEvFinalizados) lista.sortedByDescending { it.inicio } else lista
        }

        contenedor.removeAllViews()
        visibles.forEach { agregarTarjeta(it) }
        tvSinResultados.text = if (eventos.isEmpty()) "Aún no hay eventos" else "No se encontraron eventos"
        tvSinResultados.visibility = if (visibles.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun agregarTarjeta(evento: Evento) {
        val tarjeta = LayoutInflater.from(this).inflate(R.layout.item_evento, contenedor, false)

        tarjeta.findViewById<TextView>(R.id.tvNombre).text = evento.nombre
        tarjeta.findViewById<TextView>(R.id.tvFecha).text =
            if (evento.tipo.isEmpty()) evento.horario else "${evento.tipo} · ${evento.horario}"
        tarjeta.findViewById<TextView>(R.id.tvLugar).text = evento.lugar

        val confirmados = evento.personal.count { evento.respuestas[it] == Reglas.RESP_CONFIRMADO }
        val requeridos = if (evento.requeridos > 0) " de ${evento.requeridos}" else ""
        tarjeta.findViewById<TextView>(R.id.tvMeseros).text = when {
            evento.personal.isEmpty() -> "Sin personal asignado$requeridos"
            evento.capitanUid.isEmpty() -> "${evento.meseros}$requeridos meseros · Requiere capitán"
            else -> "${evento.meseros}$requeridos meseros ($confirmados confirmados) · " +
                    "Capitán: ${evento.capitanNombre}"
        }
        val estado = if (evento.requiereCapitan && !evento.finalizado) EstadoEvento.SIN_CAPITAN
        else evento.estado
        tarjeta.findViewById<TextView>(R.id.tvEstado).aplicarEstado(estado)

        val ver = tarjeta.findViewById<Button>(R.id.btnVer)
        val editar = tarjeta.findViewById<Button>(R.id.btnEditar)
        val eliminar = tarjeta.findViewById<Button>(R.id.btnEliminar)

        ver.text = if (modoAsignaciones) "Asignar" else "Ver"
        ver.setOnClickListener {
            val intent = Intent(this, EventoDetalleActivity::class.java)
            intent.putExtra(EXTRA_EVENTO_ID, evento.id)
            intent.putExtra(EventoDetalleActivity.EXTRA_ASIGNAR, modoAsignaciones)
            startActivity(intent)
        }
        if (modoAsignaciones) {
            editar.visibility = View.GONE
            eliminar.visibility = View.GONE
        } else {
            editar.isEnabled = !evento.finalizado
            editar.setOnClickListener { mostrarDialogoEvento(evento) { cargar() } }
            eliminar.setOnClickListener { confirmarEliminar(evento) }
        }
        contenedor.addView(tarjeta)
    }

    private fun confirmarEliminar(evento: Evento) {
        val aviso = if (evento.personal.isEmpty()) "Se eliminará el evento seleccionado."
        else "Se eliminará el evento y se avisará a los ${evento.meseros} meseros asignados."
        MaterialAlertDialogBuilder(this)
            .setTitle("¿Eliminar ${evento.nombre}?")
            .setMessage(aviso)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Eliminar") { _, _ ->
                Repositorio.eliminarEvento(evento) { r ->
                    r.onSuccess {
                        eventos = eventos.filter { it.id != evento.id }
                        mostrar()
                        mostrarSnackbar("Evento eliminado")
                    }.onFailure { mostrarSnackbar(it.mensaje()) }
                }
            }
            .show()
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

// Pestaña «Asignaciones»: misma pantalla, filtrada a eventos próximos
class AsignacionesActivity : EventosActivity() {
    override val modoAsignaciones = true
}

// Formulario para crear (evento == null) o editar un evento.
// Lo usan la gestión de eventos y el detalle del evento.
fun AppCompatActivity.mostrarDialogoEvento(evento: Evento?, alGuardar: ((Evento) -> Unit)? = null) {
    val vista = LayoutInflater.from(this).inflate(R.layout.dialogo_nuevo_evento, null)
    val campoNombre = vista.findViewById<EditText>(R.id.etNuevoEventoNombre)
    val spTipo = vista.findViewById<Spinner>(R.id.spNuevoEventoTipo)
    val campoLugar = vista.findViewById<EditText>(R.id.etNuevoEventoLugar)
    val botonFecha = vista.findViewById<Button>(R.id.btnElegirFecha)
    val botonHora = vista.findViewById<Button>(R.id.btnElegirHora)
    val botonHoraFin = vista.findViewById<Button>(R.id.btnElegirHoraFin)
    val campoUniforme = vista.findViewById<EditText>(R.id.etNuevoEventoUniforme)
    val campoInvitados = vista.findViewById<EditText>(R.id.etNuevoEventoInvitados)
    val campoRequeridos = vista.findViewById<EditText>(R.id.etNuevoEventoRequeridos)
    val campoObservaciones = vista.findViewById<EditText>(R.id.etNuevoEventoObservaciones)

    val adaptador = ArrayAdapter(this, android.R.layout.simple_spinner_item, Reglas.TIPOS_EVENTO)
    adaptador.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
    spTipo.adapter = adaptador

    // Fecha y hora de inicio en un solo instante; la hora de fin por separado
    val seleccion = Calendar.getInstance()
    seleccion.set(Calendar.SECOND, 0)
    seleccion.set(Calendar.MILLISECOND, 0)
    var fechaElegida = false
    var horaElegida = false
    var horaFin = -1
    var minutoFin = 0

    if (evento != null) {
        seleccion.timeInMillis = evento.inicio
        fechaElegida = true; horaElegida = true
        val fin = Calendar.getInstance().apply { timeInMillis = evento.fin }
        horaFin = fin.get(Calendar.HOUR_OF_DAY); minutoFin = fin.get(Calendar.MINUTE)
        campoNombre.setText(evento.nombre)
        spTipo.setSelection(Reglas.TIPOS_EVENTO.indexOf(evento.tipo).coerceAtLeast(0))
        campoLugar.setText(evento.lugar)
        campoUniforme.setText(evento.uniforme)
        if (evento.invitados > 0) campoInvitados.setText(evento.invitados.toString())
        if (evento.requeridos > 0) campoRequeridos.setText(evento.requeridos.toString())
        campoObservaciones.setText(evento.observaciones)
        botonFecha.text = "Fecha: ${Formato.fecha(evento.inicio)}"
        botonHora.text = "Inicio: ${Formato.hora(evento.inicio)}"
        botonHoraFin.text = "Fin: ${Formato.hora(evento.fin)}"
    }

    botonFecha.setOnClickListener {
        val selector = DatePickerDialog(
            this,
            { _, anio, mes, dia ->
                seleccion.set(anio, mes, dia)
                fechaElegida = true
                botonFecha.error = null
                botonFecha.text = "Fecha: ${Formato.fecha(seleccion.timeInMillis)}"
            },
            seleccion.get(Calendar.YEAR), seleccion.get(Calendar.MONTH),
            seleccion.get(Calendar.DAY_OF_MONTH)
        )
        // No se pueden programar eventos en fechas pasadas
        selector.datePicker.minDate = System.currentTimeMillis() - 1000
        selector.show()
    }
    botonHora.setOnClickListener {
        TimePickerDialog(this, { _, h, m ->
            seleccion.set(Calendar.HOUR_OF_DAY, h)
            seleccion.set(Calendar.MINUTE, m)
            horaElegida = true
            botonHora.error = null
            botonHora.text = "Inicio: ${Formato.hora(h, m)}"
        }, if (horaElegida) seleccion.get(Calendar.HOUR_OF_DAY) else 18,
            if (horaElegida) seleccion.get(Calendar.MINUTE) else 0, true).show()
    }
    botonHoraFin.setOnClickListener {
        TimePickerDialog(this, { _, h, m ->
            horaFin = h; minutoFin = m
            botonHoraFin.error = null
            botonHoraFin.text = "Fin: ${Formato.hora(h, m)}"
        }, if (horaFin >= 0) horaFin else 23, minutoFin, true).show()
    }

    val dialogo = MaterialAlertDialogBuilder(this)
        .setTitle(if (evento == null) "Nuevo evento" else "Editar evento")
        .setView(vista)
        .setNegativeButton("Cancelar", null)
        .setPositiveButton("Guardar", null)
        .create()

    dialogo.setOnShowListener {
        val guardar = dialogo.getButton(DialogInterface.BUTTON_POSITIVE)
        guardar.setOnClickListener {
            val nombre = campoNombre.text.toString().trim()
            val lugar = campoLugar.text.toString().trim()
            if (nombre.isEmpty()) { campoNombre.error = "Ingresa un nombre"; return@setOnClickListener }
            if (lugar.isEmpty()) { campoLugar.error = "Ingresa un lugar"; return@setOnClickListener }
            if (!fechaElegida || !horaElegida || horaFin < 0) {
                if (!fechaElegida) botonFecha.error = "Elige la fecha"
                if (!horaElegida) botonHora.error = "Elige la hora"
                if (horaFin < 0) botonHoraFin.error = "Elige la hora de fin"
                return@setOnClickListener
            }
            val inicio = seleccion.timeInMillis
            if (evento == null && inicio < System.currentTimeMillis()) {
                botonHora.error = "La hora ya pasó"; return@setOnClickListener
            }
            val fin = Reglas.calcularFin(inicio, horaFin, minutoFin)

            val datos = (evento ?: Evento(salaId = Sesion.salaId)).copy(
                nombre = nombre,
                tipo = spTipo.selectedItem.toString(),
                inicio = inicio,
                fin = fin,
                lugar = lugar,
                uniforme = campoUniforme.text.toString().trim(),
                invitados = campoInvitados.text.toString().toIntOrNull() ?: 0,
                requeridos = campoRequeridos.text.toString().toIntOrNull() ?: 0,
                observaciones = campoObservaciones.text.toString().trim()
            )
            guardar.isEnabled = false
            Repositorio.guardarEvento(datos) { r ->
                guardar.isEnabled = true
                r.onSuccess { guardado ->
                    dialogo.dismiss()
                    mostrarSnackbar(if (evento == null) "Evento programado correctamente"
                    else "Evento actualizado y personal notificado")
                    alGuardar?.invoke(guardado)
                }.onFailure {
                    // El Snackbar quedaría detrás del cuadro de diálogo
                    android.widget.Toast.makeText(this, it.mensaje(), android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    dialogo.show()
}
