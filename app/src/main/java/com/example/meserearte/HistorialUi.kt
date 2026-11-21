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
fun Activity.llenarHistorial(contenedor: LinearLayout, items: List<HistorialEvento>) {
    contenedor.removeAllViews()
    for (e in items) {
        val v = layoutInflater.inflate(R.layout.item_historial, contenedor, false)
        val incidencias = DatosReportes.incidenciasDe(e.nombre)

        v.findViewById<TextView>(R.id.tvHistNombre).text = e.nombre
        v.findViewById<TextView>(R.id.tvHistPorcentaje).text = "${e.porcentaje}%"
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

// Formulario para registrar una incidencia (lo usan administrador y capitán)
fun Activity.mostrarDialogoIncidencia(reportadaPor: String, alGuardar: () -> Unit) {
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

    val eventos = DatosReportes.nombresEventos()
    val meseros = DatosAsistencias.lista.map { it.nombre }
    spEvento.adapter = adaptador(eventos)
    spMesero.adapter = adaptador(meseros)
    spGravedad.adapter = adaptador(DatosReportes.gravedades)

    val dialogo = MaterialAlertDialogBuilder(this)
        .setTitle("Registrar incidencia")
        .setView(vista)
        .setNegativeButton("Cancelar", null)
        .setPositiveButton("Guardar", null)
        .create()

    dialogo.setOnShowListener {
        dialogo.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val descripcion = etDescripcion.text.toString().trim()
            if (descripcion.isEmpty()) {
                etDescripcion.error = "Describe lo ocurrido"
                return@setOnClickListener
            }
            DatosReportes.agregarIncidencia(
                eventos[spEvento.selectedItemPosition],
                meseros[spMesero.selectedItemPosition],
                descripcion,
                DatosReportes.gravedades[spGravedad.selectedItemPosition],
                reportadaPor
            )
            dialogo.dismiss()
            alGuardar()
            mostrarSnackbar("Incidencia registrada")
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
