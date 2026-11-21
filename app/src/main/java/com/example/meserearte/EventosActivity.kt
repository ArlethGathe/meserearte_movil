package com.example.meserearte

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Calendar

class EventosActivity : AppCompatActivity() {

    private lateinit var contenedor: LinearLayout
    private lateinit var tvSinResultados: TextView
    private lateinit var etBuscar: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_eventos)
        findViewById<View>(R.id.eventosRoot).ajustarBarrasDelSistema()

        // Barra superior, menú y pestañas
        configurarBarraAdmin(R.id.tabEventos)

        contenedor = findViewById(R.id.llEventos)
        tvSinResultados = findViewById(R.id.tvSinResultados)
        etBuscar = findViewById(R.id.etBuscar)

        // Crear una tarjeta por cada evento
        for (evento in DatosEventos.gestion) {
            agregarTarjeta(evento)
        }

        // La búsqueda filtra las tarjetas mientras se escribe
        etBuscar.doAfterTextChanged { texto ->
            filtrar(texto?.toString() ?: "")
        }

        findViewById<Button>(R.id.btnNuevoEvento).setOnClickListener {
            mostrarDialogoNuevoEvento()
        }
    }

    // Formulario con los widgets DatePicker y TimePicker
    private fun mostrarDialogoNuevoEvento() {
        val vista = LayoutInflater.from(this).inflate(R.layout.dialogo_nuevo_evento, null)
        val campoNombre = vista.findViewById<EditText>(R.id.etNuevoEventoNombre)
        val campoLugar = vista.findViewById<EditText>(R.id.etNuevoEventoLugar)
        val botonFecha = vista.findViewById<Button>(R.id.btnElegirFecha)
        val botonHora = vista.findViewById<Button>(R.id.btnElegirHora)

        // Fecha y hora elegidas (se guardan como un solo instante)
        val seleccion = Calendar.getInstance()
        seleccion.set(Calendar.SECOND, 0)
        seleccion.set(Calendar.MILLISECOND, 0)
        var fechaElegida = false
        var horaElegida = false

        botonFecha.setOnClickListener {
            val selector = DatePickerDialog(
                this,
                { _, anio, mes, dia ->
                    seleccion.set(anio, mes, dia)
                    fechaElegida = true
                    botonFecha.text = "Fecha: ${Formato.fecha(seleccion.timeInMillis)}"
                },
                seleccion.get(Calendar.YEAR),
                seleccion.get(Calendar.MONTH),
                seleccion.get(Calendar.DAY_OF_MONTH)
            )
            // No se pueden programar eventos en fechas pasadas
            selector.datePicker.minDate = System.currentTimeMillis() - 1000
            selector.show()
        }

        botonHora.setOnClickListener {
            TimePickerDialog(
                this,
                { _, hora, minuto ->
                    seleccion.set(Calendar.HOUR_OF_DAY, hora)
                    seleccion.set(Calendar.MINUTE, minuto)
                    horaElegida = true
                    botonHora.text = "Hora: ${Formato.hora(hora, minuto)}"
                },
                18, 0, true
            ).show()
        }

        val dialogo = MaterialAlertDialogBuilder(this)
            .setTitle("Nuevo evento")
            .setView(vista)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar", null)
            .create()

        dialogo.setOnShowListener {
            dialogo.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val nombre = campoNombre.text.toString().trim()
                val lugar = campoLugar.text.toString().trim()

                if (nombre.isEmpty()) {
                    campoNombre.error = "Ingresa un nombre"
                    return@setOnClickListener
                }
                if (lugar.isEmpty()) {
                    campoLugar.error = "Ingresa un lugar"
                    return@setOnClickListener
                }
                if (!fechaElegida || !horaElegida) {
                    // El Snackbar queda detrás del cuadro; se avisa en los botones
                    if (!fechaElegida) botonFecha.error = "Elige la fecha"
                    if (!horaElegida) botonHora.error = "Elige la hora"
                    return@setOnClickListener
                }

                val nuevo = Evento(
                    nombre, seleccion.timeInMillis, lugar, 0, EstadoEvento.PROGRAMADO
                )
                DatosEventos.lista.add(nuevo)
                etBuscar.setText("")
                agregarTarjeta(nuevo)
                filtrar("")
                dialogo.dismiss()
                mostrarSnackbar("Evento programado correctamente")
            }
        }
        dialogo.show()
    }

    // Infla la tarjeta de un evento y le asigna sus datos y acciones
    private fun agregarTarjeta(evento: Evento) {
        val tarjeta = LayoutInflater.from(this)
            .inflate(R.layout.item_evento, contenedor, false)

        tarjeta.tag = evento

        tarjeta.findViewById<TextView>(R.id.tvNombre).text = evento.nombre
        tarjeta.findViewById<TextView>(R.id.tvFecha).text = evento.fecha
        tarjeta.findViewById<TextView>(R.id.tvLugar).text = evento.lugar
        tarjeta.findViewById<TextView>(R.id.tvMeseros).text =
            "${evento.meseros} meseros asignados"
        tarjeta.findViewById<TextView>(R.id.tvEstado).aplicarEstado(evento.estado)

        tarjeta.findViewById<Button>(R.id.btnVer).setOnClickListener {
            avisarEnDesarrollo("Ver ${evento.nombre}")
        }
        tarjeta.findViewById<Button>(R.id.btnEditar).setOnClickListener {
            avisarEnDesarrollo("Editar ${evento.nombre}")
        }
        tarjeta.findViewById<Button>(R.id.btnEliminar).setOnClickListener {
            confirmarEliminar(tarjeta)
        }

        contenedor.addView(tarjeta)
        actualizarMensajeVacio()
    }

    // Alerta de confirmación antes de eliminar
    private fun confirmarEliminar(tarjeta: View) {
        MaterialAlertDialogBuilder(this)
            .setTitle("¿Eliminar evento?")
            .setMessage("Se eliminará el evento seleccionado.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Eliminar") { _, _ -> eliminar(tarjeta) }
            .show()
    }

    // Retira la tarjeta y el evento, y ofrece deshacer con un Snackbar
    private fun eliminar(tarjeta: View) {
        val evento = tarjeta.tag as Evento
        val posicionTarjeta = contenedor.indexOfChild(tarjeta)
        val posicionDato = DatosEventos.eliminar(evento)
        contenedor.removeView(tarjeta)
        actualizarMensajeVacio()

        mostrarSnackbar("Evento eliminado", "Deshacer") {
            DatosEventos.restaurar(posicionDato, evento)
            contenedor.addView(tarjeta, minOf(posicionTarjeta, contenedor.childCount))
            actualizarMensajeVacio()
        }
    }

    // Muestra solo las tarjetas cuyo nombre contiene el texto buscado
    private fun filtrar(texto: String) {
        val busqueda = texto.trim()
        for (i in 0 until contenedor.childCount) {
            val tarjeta = contenedor.getChildAt(i)
            val nombre = (tarjeta.tag as? Evento)?.nombre ?: ""
            tarjeta.visibility =
                if (nombre.contains(busqueda, ignoreCase = true)) View.VISIBLE
                else View.GONE
        }
        actualizarMensajeVacio()
    }

    private fun actualizarMensajeVacio() {
        var visibles = 0
        for (i in 0 until contenedor.childCount) {
            if (contenedor.getChildAt(i).visibility == View.VISIBLE) visibles++
        }
        tvSinResultados.visibility = if (visibles == 0) View.VISIBLE else View.GONE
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
