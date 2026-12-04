package com.example.meserearte

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// Chip con el estado de asistencia de un mesero
fun TextView.aplicarChipAsistencia(estado: Int) {
    val (texto, fondo, color) = when (estado) {
        1 -> Triple("Asistencia", R.drawable.bg_chip_confirmed, R.color.ok_text)
        2 -> Triple("Retardo", R.drawable.bg_chip_pending, R.color.warn_text)
        3 -> Triple("Inasistencia", R.drawable.bg_chip_cancelled, R.color.bad_text)
        else -> Triple("Sin registrar", R.drawable.bg_chip_pending, R.color.warn_text)
    }
    text = texto
    setBackgroundResource(fondo)
    setTextColor(context.getColor(color))
}

// Tarjetas del historial de eventos (Vistas 6 y 17)
fun Activity.llenarHistorial(
    contenedor: LinearLayout,
    items: List<HistorialEvento>,
    todasIncidencias: List<Incidencia>,
    alTocar: ((HistorialEvento) -> Unit)? = null
) {
    contenedor.removeAllViews()
    for (e in items) {
        val v = layoutInflater.inflate(R.layout.item_historial, contenedor, false)
        val incidencias = DatosReportes.incidenciasDe(e.eventoId, todasIncidencias)

        v.findViewById<TextView>(R.id.tvHistNombre).text = e.nombre
        v.findViewById<TextView>(R.id.tvHistPorcentaje).text =
            if (e.conReporte) "${e.porcentaje}%" else "Sin reporte"
        v.findViewById<TextView>(R.id.tvHistFecha).text = "${e.fecha} · ${e.lugar}"
        v.findViewById<TextView>(R.id.tvHistCapitan).text = "Capitán: ${e.capitan}"
        v.findViewById<ProgressBar>(R.id.pbHistAsistencia).progress = e.porcentaje
        v.findViewById<TextView>(R.id.tvHistAsist).text = "${e.asistencias} asist."
        v.findViewById<TextView>(R.id.tvHistRet).text = "${e.retardos} retardos"
        v.findViewById<TextView>(R.id.tvHistInas).text = "${e.inasistencias} inasist."
        v.findViewById<TextView>(R.id.tvHistIncid).text = when (incidencias) {
            0 -> "Sin incidencias"
            1 -> "1 incidencia reportada"
            else -> "$incidencias incidencias reportadas"
        }
        if (alTocar != null) v.setOnClickListener { alTocar(e) }
        contenedor.addView(v)
    }
}

// Fila genérica de reporte (título, detalle, barra de progreso y chip opcionales)
fun Activity.agregarFila(
    contenedor: LinearLayout,
    titulo: String,
    subtitulo: String,
    detalle: String,
    progreso: Int? = null,
    chipTexto: String? = null,
    chipFondo: Int = R.drawable.bg_chip_pending,
    chipColor: Int = R.color.warn_text
) {
    val v = layoutInflater.inflate(R.layout.item_reporte_fila, contenedor, false)
    v.findViewById<TextView>(R.id.tvFilaTitulo).text = titulo
    v.findViewById<TextView>(R.id.tvFilaSubtitulo).text = subtitulo
    v.findViewById<TextView>(R.id.tvFilaDetalle).text = detalle

    val barra = v.findViewById<ProgressBar>(R.id.pbFila)
    if (progreso == null) barra.visibility = View.GONE else barra.progress = progreso

    val chip = v.findViewById<TextView>(R.id.tvFilaChip)
    if (chipTexto == null) {
        chip.visibility = View.GONE
    } else {
        chip.text = chipTexto
        chip.setBackgroundResource(chipFondo)
        chip.setTextColor(getColor(chipColor))
    }
    contenedor.addView(v)
}

// Filas de incidencias (Vistas 8 y 17)
fun Activity.llenarIncidencias(contenedor: LinearLayout, lista: List<Incidencia>) {
    contenedor.removeAllViews()
    for (i in lista.sortedByDescending { it.fecha }) {
        val (fondo, color) = when (i.gravedad) {
            "Grave" -> Pair(R.drawable.bg_chip_cancelled, R.color.bad_text)
            "Moderada" -> Pair(R.drawable.bg_chip_pending, R.color.warn_text)
            else -> Pair(R.drawable.bg_chip_confirmed, R.color.ok_text)
        }
        agregarFila(
            contenedor,
            "${i.evento} · ${i.mesero}",
            i.descripcion,
            "${Formato.fechaHora(i.fecha)} · Reportó: ${i.reportadaPor}",
            null, i.gravedad, fondo, color
        )
    }
}

// Formulario para registrar una incidencia (lo usan administrador y capitán).
// Solo se listan eventos con personal; el mesero se elige del equipo del evento.
fun Activity.mostrarDialogoIncidencia(eventos: List<Evento>, alGuardar: () -> Unit) {
    val conEquipo = eventos.filter { it.personal.isNotEmpty() }
    if (conEquipo.isEmpty()) {
        mostrarSnackbar("No hay eventos con personal asignado")
        return
    }
    val vista = layoutInflater.inflate(R.layout.dialogo_incidencia, null)
    val spEvento = vista.findViewById<Spinner>(R.id.spIncEvento)
    val spMesero = vista.findViewById<Spinner>(R.id.spIncMesero)
    val spGravedad = vista.findViewById<Spinner>(R.id.spIncGravedad)
    val etDescripcion = vista.findViewById<EditText>(R.id.etIncDescripcion)

    fun adaptador(opciones: List<String>): ArrayAdapter<String> {
        val a = ArrayAdapter(this, android.R.layout.simple_spinner_item, opciones)
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        return a
    }

    var equipo = listOf<String>()
    fun cargarEquipo(e: Evento) {
        equipo = e.personal.sortedBy { e.nombres[it] ?: "" }
        spMesero.adapter = adaptador(equipo.map { e.nombres[it] ?: "Mesero" })
    }

    spEvento.adapter = adaptador(conEquipo.map { "${it.nombre} (${Formato.fecha(it.inicio)})" })
    spGravedad.adapter = adaptador(DatosReportes.gravedades)
    cargarEquipo(conEquipo.first())
    spEvento.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
        override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        override fun onItemSelected(p: android.widget.AdapterView<*>?, v: View?, pos: Int, id: Long) {
            cargarEquipo(conEquipo[pos])
        }
    }

    val dialogo = MaterialAlertDialogBuilder(this)
        .setTitle("Registrar incidencia")
        .setView(vista)
        .setNegativeButton("Cancelar", null)
        .setPositiveButton("Guardar", null)
        .create()

    dialogo.setOnShowListener {
        val boton = dialogo.getButton(DialogInterface.BUTTON_POSITIVE)
        boton.setOnClickListener {
            val descripcion = etDescripcion.text.toString().trim()
            if (descripcion.isEmpty()) {
                etDescripcion.error = "Describe lo ocurrido"
                return@setOnClickListener
            }
            val evento = conEquipo[spEvento.selectedItemPosition]
            val mesero = equipo.getOrNull(spMesero.selectedItemPosition) ?: return@setOnClickListener
            boton.isEnabled = false
            Repositorio.registrarIncidencia(
                evento, mesero, descripcion,
                DatosReportes.gravedades[spGravedad.selectedItemPosition]
            ) { r ->
                boton.isEnabled = true
                r.onSuccess {
                    dialogo.dismiss()
                    alGuardar()
                    mostrarSnackbar("Incidencia registrada")
                }.onFailure {
                    android.widget.Toast.makeText(this, it.mensaje(), android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    dialogo.show()
}

// Intent implícito: compartir texto plano con otra aplicación
fun Activity.compartirTexto(asunto: String, texto: String) {
    val intent = Intent(Intent.ACTION_SEND)
    intent.type = "text/plain"
    intent.putExtra(Intent.EXTRA_SUBJECT, asunto)
    intent.putExtra(Intent.EXTRA_TEXT, texto)
    try {
        startActivity(Intent.createChooser(intent, "Compartir"))
    } catch (e: ActivityNotFoundException) {
        mostrarSnackbar("No hay una aplicación para compartir")
    }
}

// Intent implícito: abrir el lugar en una aplicación de mapas
fun Activity.abrirMapa(lugar: String) {
    val consulta = Uri.encode(lugar)
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$consulta")))
    } catch (e: ActivityNotFoundException) {
        try {
            val web = Uri.parse("https://www.google.com/maps/search/?api=1&query=$consulta")
            startActivity(Intent(Intent.ACTION_VIEW, web))
        } catch (e2: ActivityNotFoundException) {
            mostrarSnackbar("No hay una aplicación de mapas instalada")
        }
    }
}

// Lista de avisos dentro de un ScrollView (misma tarjeta que AvisoAdapter)
fun Activity.llenarAvisos(contenedor: LinearLayout, avisos: List<Aviso>, alTocar: ((Aviso) -> Unit)? = null) {
    contenedor.removeAllViews()
    for (aviso in avisos) {
        val v = layoutInflater.inflate(R.layout.item_aviso, contenedor, false)
        v.findViewById<TextView>(R.id.tvAvisoTitulo).text = aviso.titulo
        v.findViewById<TextView>(R.id.tvAvisoMensaje).text = aviso.mensaje
        v.findViewById<TextView>(R.id.tvAvisoMeta).text = listOf(
            aviso.evento, Formato.fechaHora(aviso.fecha)
        ).filter { it.isNotEmpty() }.joinToString(" · ")
        v.findViewById<TextView>(R.id.tvAvisoTipo).text = aviso.tipo
        v.findViewById<View>(R.id.vAvisoPunto).visibility = if (aviso.leido) View.INVISIBLE else View.VISIBLE
        v.findViewById<TextView>(R.id.tvAvisoTitulo).alpha = if (aviso.leido) 0.65f else 1f
        if (alTocar != null) v.setOnClickListener { alTocar(aviso) }
        contenedor.addView(v)
    }
}
