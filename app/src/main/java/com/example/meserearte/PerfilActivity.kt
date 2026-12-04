package com.example.meserearte

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.materialswitch.MaterialSwitch

// Vista 13: perfil del mesero (guardado en Firestore)
class PerfilActivity : AppCompatActivity() {

    private lateinit var etNombre: EditText
    private lateinit var etApellido: EditText
    private lateinit var etTelefono: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_perfil)
        findViewById<View>(R.id.perfilRoot).ajustarBarrasDelSistema()
        configurarBarraMesero(0)

        etNombre = findViewById(R.id.etPerfilNombre)
        etApellido = findViewById(R.id.etPerfilApellido)
        etTelefono = findViewById(R.id.etPerfilTelefono)
        val swRecordatorios = findViewById<MaterialSwitch>(R.id.swRecordatorios)
        val btnGuardar = findViewById<Button>(R.id.btnGuardarPerfil)

        requerirSesion(Reglas.ROL_MESERO) { usuario ->
            etNombre.setText(usuario.nombre)
            etApellido.setText(usuario.apellido)
            etTelefono.setText(usuario.telefono)
            swRecordatorios.isChecked = usuario.recordatorios
            mostrarCabecera(usuario)
            cargarResumen()
        }

        btnGuardar.setOnClickListener {
            val nombre = etNombre.text.toString().trim()
            val apellido = etApellido.text.toString().trim()
            val telefono = etTelefono.text.toString().trim()
            if (nombre.isEmpty()) { etNombre.requestFocus(); mostrarSnackbar("Escribe tu nombre"); return@setOnClickListener }
            if (apellido.isEmpty()) { etApellido.requestFocus(); mostrarSnackbar("Escribe tu apellido"); return@setOnClickListener }
            if (!Regex("^\\d{10}$").matches(telefono)) {
                etTelefono.requestFocus(); mostrarSnackbar("El teléfono debe tener 10 dígitos"); return@setOnClickListener
            }
            btnGuardar.isEnabled = false
            Repositorio.actualizarMiPerfil(nombre, apellido, telefono, swRecordatorios.isChecked) { r ->
                btnGuardar.isEnabled = true
                r.onSuccess {
                    mostrarCabecera(it)
                    mostrarSnackbar("Perfil actualizado")
                }.onFailure { mostrarSnackbar(it.mensaje()) }
            }
        }

        findViewById<Button>(R.id.btnPerfilCerrarSesion).setOnClickListener {
            confirmarCerrarSesion()
        }
    }

    private fun cargarResumen() {
        Repositorio.misEventos { r ->
            r.onSuccess { lista ->
                val proximos = lista.filter { !it.finalizado }
                val confirmados = proximos.count { it.disponibilidad == EstadoEvento.CONFIRMADA }
                val historial = lista.count { it.finalizado && it.respuestas[Sesion.uid] == Reglas.RESP_CONFIRMADO }
                findViewById<TextView>(R.id.tvPerfilAsignados).text =
                    "Eventos asignados: ${proximos.size} · Participaciones: $historial"
                findViewById<TextView>(R.id.tvPerfilConfirmados).text =
                    "Eventos confirmados: $confirmados · Como capitán: ${lista.count { it.capitanUid == Sesion.uid }}"
            }
        }
        Repositorio.bandeja { r ->
            r.onSuccess { avisos ->
                findViewById<TextView>(R.id.tvPerfilSinLeer).text =
                    "Avisos sin leer: ${avisos.count { !it.leido }}"
            }
        }
    }

    // Iniciales, nombre y correo en la parte superior
    private fun mostrarCabecera(usuario: Usuario) {
        val nombre = usuario.nombreCompleto
        findViewById<TextView>(R.id.tvAvatar).text = nombre
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "M" }
        findViewById<TextView>(R.id.tvPerfilNombre).text = nombre
        findViewById<TextView>(R.id.tvPerfilCorreo).text = usuario.correo.ifEmpty { "Sin correo" }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_mesero, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuMesero(item) || super.onOptionsItemSelected(item)
}
