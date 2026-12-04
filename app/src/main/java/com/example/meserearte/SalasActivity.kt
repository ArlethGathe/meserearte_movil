package com.example.meserearte

import android.app.AlertDialog
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// Gestión de salas del administrador: crear, editar, activar/desactivar,
// compartir o renovar el código y consultar a los integrantes.
class SalasActivity : AppCompatActivity() {

    private lateinit var contenedor: LinearLayout
    private lateinit var vacio: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_salas)
        findViewById<View>(R.id.salasRoot).ajustarBarrasDelSistema()
        configurarBarraAdmin(R.id.tabSalas)

        contenedor = findViewById(R.id.llSalas)
        vacio = findViewById(R.id.tvSalasVacio)

        findViewById<Button>(R.id.btnNuevaSala).setOnClickListener { dialogoSala(null) }
        requerirSesion(Reglas.ROL_ADMIN) { cargar() }
    }

    private fun cargar() {
        Repositorio.salasDelAdmin { r ->
            r.onSuccess { mostrar(it) }
                .onFailure {
                    vacio.text = it.mensaje()
                    vacio.visibility = View.VISIBLE
                }
        }
    }

    private fun mostrar(salas: List<Sala>) {
        contenedor.removeAllViews()
        vacio.text = "Aún no tienes salas"
        vacio.visibility = if (salas.isEmpty()) View.VISIBLE else View.GONE
        val activa = Sesion.salaId

        for (sala in salas) {
            val v = layoutInflater.inflate(R.layout.item_sala, contenedor, false)
            v.findViewById<TextView>(R.id.tvSalaNombre).text = sala.nombre
            v.findViewById<TextView>(R.id.tvSalaCodigo).text = sala.codigo

            val chip = v.findViewById<TextView>(R.id.tvSalaEstado)
            when {
                sala.id == activa -> {
                    chip.text = "En uso"
                    chip.setBackgroundResource(R.drawable.bg_chip_confirmed)
                    chip.setTextColor(getColor(R.color.ok_text))
                }
                sala.activa -> {
                    chip.text = "Activa"
                    chip.setBackgroundResource(R.drawable.bg_chip_pending)
                    chip.setTextColor(getColor(R.color.warn_text))
                }
                else -> {
                    chip.text = "Inactiva"
                    chip.setBackgroundResource(R.drawable.bg_chip_cancelled)
                    chip.setTextColor(getColor(R.color.bad_text))
                }
            }

            val detalle = v.findViewById<TextView>(R.id.tvSalaDetalle)
            detalle.text = sala.descripcion.ifEmpty { "Cargando integrantes…" }
            Repositorio.miembrosDeSala(sala.id) { r ->
                r.onSuccess { lista ->
                    val texto = "${lista.size} integrantes · ${lista.count { it.activo }} activos"
                    detalle.text = if (sala.descripcion.isEmpty()) texto
                    else "${sala.descripcion}\n$texto"
                }
            }

            val usar = v.findViewById<Button>(R.id.btnSalaUsar)
            usar.isEnabled = sala.id != activa
            usar.text = if (sala.id == activa) "En uso" else "Usar"
            usar.setOnClickListener {
                Repositorio.cambiarSalaActiva(sala.id) { r ->
                    r.onSuccess {
                        mostrarSnackbar("Ahora trabajas con ${sala.nombre}")
                        cargar()
                    }.onFailure { mostrarSnackbar(it.mensaje()) }
                }
            }
            v.findViewById<Button>(R.id.btnSalaIntegrantes).setOnClickListener { verIntegrantes(sala) }
            v.findViewById<Button>(R.id.btnSalaEditar).setOnClickListener { dialogoSala(sala) }
            v.findViewById<Button>(R.id.btnSalaCompartir).setOnClickListener {
                compartirTexto("Código de sala MesereArte",
                    "Únete a la sala ${sala.nombre} en MesereArte con el código: ${sala.codigo}")
            }
            v.findViewById<Button>(R.id.btnSalaNuevoCodigo).setOnClickListener { renovarCodigo(sala) }
            contenedor.addView(v)
        }
    }

    // Crear (sala == null) o editar una sala
    private fun dialogoSala(sala: Sala?) {
        val margen = (20 * resources.displayMetrics.density).toInt()
        val nombre = EditText(this).apply {
            hint = "Nombre de la sala"; setSingleLine(); setText(sala?.nombre ?: "")
        }
        val descripcion = EditText(this).apply {
            hint = "Descripción (opcional)"; setText(sala?.descripcion ?: "")
        }
        val activa = CheckBox(this).apply {
            text = "Sala activa (el código permite registrarse)"
            isChecked = sala?.activa ?: true
            buttonTintList = getColorStateList(R.color.burgundy)
            visibility = if (sala == null) View.GONE else View.VISIBLE
        }
        val campos = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(margen, 0, margen, 0)
            addView(nombre); addView(descripcion); addView(activa)
        }
        val dialogo = MaterialAlertDialogBuilder(this)
            .setTitle(if (sala == null) "Nueva sala" else "Editar sala")
            .setView(campos)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar", null)
            .create()
        dialogo.setOnShowListener {
            dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val n = nombre.text.toString().trim()
                if (n.isEmpty()) { nombre.error = "Escribe un nombre"; return@setOnClickListener }
                if (sala == null) {
                    Repositorio.crearSala(n) { r ->
                        r.onSuccess { mostrarSnackbar("Sala creada"); cargar() }
                            .onFailure { mostrarSnackbar(it.mensaje()) }
                    }
                } else {
                    if (!activa.isChecked && sala.id == Sesion.salaId) {
                        mostrarSnackbar("Usa otra sala antes de desactivar la sala en uso")
                        return@setOnClickListener
                    }
                    Repositorio.actualizarSala(sala, n, descripcion.text.toString().trim(),
                        activa.isChecked) { r ->
                        r.onSuccess { mostrarSnackbar("Sala actualizada"); cargar() }
                            .onFailure { mostrarSnackbar(it.mensaje()) }
                    }
                }
                dialogo.dismiss()
            }
        }
        dialogo.show()
    }

    private fun renovarCodigo(sala: Sala) {
        MaterialAlertDialogBuilder(this)
            .setTitle("¿Generar un nuevo código?")
            .setMessage("El código ${sala.codigo} dejará de funcionar. Los meseros ya registrados no se ven afectados.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Generar") { _, _ ->
                Repositorio.regenerarCodigo(sala) { r ->
                    r.onSuccess { mostrarSnackbar("Nuevo código: $it"); cargar() }
                        .onFailure { mostrarSnackbar(it.mensaje()) }
                }
            }
            .show()
    }

    private fun verIntegrantes(sala: Sala) {
        Repositorio.miembrosDeSala(sala.id) { r ->
            r.onSuccess { lista ->
                val texto = if (lista.isEmpty()) "Aún no hay meseros. Comparte el código ${sala.codigo}."
                else lista.joinToString("\n") {
                    "• ${it.nombreCompleto} · ${it.telefono.ifEmpty { "sin teléfono" }}" +
                            if (it.activo) "" else " (inactivo)"
                }
                MaterialAlertDialogBuilder(this)
                    .setTitle("Integrantes de ${sala.nombre}")
                    .setMessage(texto)
                    .setPositiveButton("Cerrar", null)
                    .show()
            }.onFailure { mostrarSnackbar(it.mensaje()) }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_admin, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuAdmin(item) || super.onOptionsItemSelected(item)
}
