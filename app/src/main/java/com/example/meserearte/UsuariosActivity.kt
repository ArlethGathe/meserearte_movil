package com.example.meserearte

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class UsuariosActivity : AppCompatActivity() {

    private lateinit var adapter: MeseroAdapter
    private lateinit var buscar: EditText
    private lateinit var filtros: ChipGroup
    private lateinit var contador: TextView
    private lateinit var vacio: TextView

    private var meseros = listOf<Mesero>()
    private var eventos = listOf<Evento>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_usuarios)
        findViewById<View>(R.id.usuariosRoot).ajustarBarrasDelSistema()
        configurarBarraAdmin(R.id.tabUsuarios)

        buscar = findViewById(R.id.etBuscarMesero)
        filtros = findViewById(R.id.chipFiltroMeseros)
        contador = findViewById(R.id.tvUsuariosActivos)
        vacio = findViewById(R.id.tvUsuariosVacio)
        adapter = MeseroAdapter(
            alCambiar = { mesero, activo -> cambiarActivo(mesero, activo) },
            alVer = { m -> verDetalle(m) },
            alEditar = { m -> editarMesero(m) }
        )
        val lista = findViewById<RecyclerView>(R.id.rvMeseros)
        lista.layoutManager = LinearLayoutManager(this)
        lista.adapter = adapter
        buscar.doAfterTextChanged { refrescar() }
        filtros.setOnCheckedStateChangeListener { _, _ -> refrescar() }

        findViewById<Button>(R.id.btnNuevoMesero).setOnClickListener { invitar() }

        requerirSesion(Reglas.ROL_ADMIN) { cargar() }
    }

    private fun cargar() {
        val salaId = Sesion.salaId
        Repositorio.eventosDeSala(salaId) { r ->
            eventos = r.getOrDefault(emptyList())
            Repositorio.miembrosDeSala(salaId) { m ->
                m.onSuccess { lista ->
                    // Eventos finalizados en los que el mesero confirmó
                    lista.forEach { mesero ->
                        mesero.eventos = eventos.count {
                            it.finalizado && it.respuestas[mesero.uid] == Reglas.RESP_CONFIRMADO
                        }
                    }
                    meseros = lista
                    refrescar()
                }.onFailure { mostrarSnackbar(it.mensaje()) }
            }
        }
    }

    private fun refrescar() {
        val texto = buscar.text.toString().trim()
        val estado = filtros.checkedChipId
        val visibles = meseros.filter { mesero ->
            (mesero.nombreCompleto.contains(texto, ignoreCase = true) ||
                    mesero.correo.contains(texto, ignoreCase = true) ||
                    mesero.telefono.contains(texto)) && when (estado) {
                R.id.chipActivos -> mesero.activo
                R.id.chipInactivos -> !mesero.activo
                else -> true
            }
        }
        adapter.actualizar(visibles)
        vacio.text = if (meseros.isEmpty()) "Aún no hay meseros. Comparte el código de tu sala."
        else "No hay meseros que coincidan"
        vacio.visibility = if (visibles.isEmpty()) View.VISIBLE else View.GONE
        contador.text = "Meseros activos: ${meseros.count { it.activo }} de ${meseros.size}"
    }

    private fun cambiarActivo(mesero: Mesero, activo: Boolean) {
        Repositorio.cambiarActivo(mesero, activo) { r ->
            r.onSuccess {
                meseros = meseros.map { if (it.uid == mesero.uid) it.copy(activo = activo) else it }
                refrescar()
                mostrarSnackbar("${mesero.nombreCompleto}: ${if (activo) "Activo" else "Inactivo"}")
            }.onFailure {
                refrescar()
                mostrarSnackbar(it.mensaje())
            }
        }
    }

    private fun verDetalle(m: Mesero) {
        val proximos = eventos.filter { !it.finalizado && m.uid in it.personal }
        val texto = buildString {
            append("Correo: ${m.correo}\n")
            append("Teléfono: ${m.telefono.ifEmpty { "—" }}\n")
            append("Estado: ${if (m.activo) "Activo" else "Inactivo"}\n")
            append("Eventos participados: ${m.eventos}\n")
            append("Veces como capitán: ${eventos.count { it.capitanUid == m.uid }}\n")
            if (proximos.isNotEmpty()) {
                append("\nPróximos eventos:\n")
                proximos.forEach {
                    append("• ${it.nombre} (${it.fecha}) · ${it.respuestas[m.uid] ?: Reglas.RESP_PENDIENTE}")
                    if (it.capitanUid == m.uid) append(" · Capitán")
                    append("\n")
                }
            }
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(m.nombreCompleto)
            .setMessage(texto)
            .setPositiveButton("Cerrar", null)
            .show()
    }

    private fun editarMesero(mesero: Mesero) {
        val margen = (20 * resources.displayMetrics.density).toInt()
        val campoNombre = EditText(this).apply {
            hint = "Nombre"; setSingleLine(); setText(mesero.nombre)
        }
        val campoApellido = EditText(this).apply {
            hint = "Apellido"; setSingleLine(); setText(mesero.apellido)
        }
        val campoTelefono = EditText(this).apply {
            hint = "Teléfono (10 dígitos)"; setSingleLine(); setText(mesero.telefono)
            inputType = android.text.InputType.TYPE_CLASS_PHONE
        }
        val campos = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(margen, 0, margen, 0)
            addView(campoNombre); addView(campoApellido); addView(campoTelefono)
        }
        val dialogo = MaterialAlertDialogBuilder(this)
            .setTitle("Editar mesero")
            .setView(campos)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar", null)
            .create()
        dialogo.setOnShowListener {
            dialogo.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val nombre = campoNombre.text.toString().trim()
                val apellido = campoApellido.text.toString().trim()
                val telefono = campoTelefono.text.toString().trim()
                if (nombre.isEmpty()) { campoNombre.error = "Escribe un nombre"; return@setOnClickListener }
                if (apellido.isEmpty()) { campoApellido.error = "Escribe un apellido"; return@setOnClickListener }
                if (telefono.isNotEmpty() && !Regex("^\\d{10}$").matches(telefono)) {
                    campoTelefono.error = "10 dígitos"; return@setOnClickListener
                }
                Repositorio.actualizarMiembro(mesero, nombre, apellido, telefono) { r ->
                    r.onSuccess {
                        dialogo.dismiss()
                        cargar()
                        mostrarSnackbar("Mesero actualizado")
                    }.onFailure { mostrarSnackbar(it.mensaje()) }
                }
            }
        }
        dialogo.show()
    }

    // Los meseros crean su propia cuenta con el código de la sala
    private fun invitar() {
        Repositorio.obtenerSala(Sesion.salaId) { r ->
            r.onSuccess { sala ->
                compartirTexto("Código de sala MesereArte",
                    "Únete a la sala ${sala.nombre} en MesereArte. " +
                            "Descarga la app, elige «Mesero: tengo un código de sala» y escribe: ${sala.codigo}")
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
