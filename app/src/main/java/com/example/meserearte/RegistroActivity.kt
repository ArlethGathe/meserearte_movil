package com.example.meserearte

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class RegistroActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_registro)
        findViewById<View>(R.id.registroRoot).ajustarBarrasDelSistema()

        val rgRol = findViewById<RadioGroup>(R.id.rgRolRegistro)
        val etNombre = findViewById<EditText>(R.id.etNombre)
        val etApellido = findViewById<EditText>(R.id.etApellido)
        val etCorreo = findViewById<EditText>(R.id.etCorreoRegistro)
        val etContrasena = findViewById<EditText>(R.id.etContrasenaRegistro)
        val etTelefono = findViewById<EditText>(R.id.etTelefonoRegistro)
        val etSala = findViewById<EditText>(R.id.etSala)
        val tvSalaEtiqueta = findViewById<TextView>(R.id.tvSalaEtiqueta)
        val cbPrivacidad = findViewById<CheckBox>(R.id.cbPrivacidad)
        val btnCrearSala = findViewById<Button>(R.id.btnCrearSala)
        val btnUnirme = findViewById<Button>(R.id.btnUnirme)
        val tvVolverLogin = findViewById<TextView>(R.id.tvVolverLogin)

        // El administrador no escribe nada de la sala: se crea automáticamente
        // con un código único. Solo el mesero escribe el código para unirse.
        fun mostrarCamposDe(checkedId: Int) {
            if (checkedId == R.id.rbRegistroAdmin) {
                tvSalaEtiqueta.visibility = View.GONE
                etSala.visibility = View.GONE
                etSala.error = null
                btnCrearSala.visibility = View.VISIBLE
                btnUnirme.visibility = View.GONE
            } else if (checkedId == R.id.rbRegistroMesero) {
                tvSalaEtiqueta.visibility = View.VISIBLE
                etSala.visibility = View.VISIBLE
                tvSalaEtiqueta.text = "Código de sala"
                etSala.hint = "Ejemplo: MESA7K2QX"
                etSala.inputType = android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                btnCrearSala.visibility = View.GONE
                btnUnirme.visibility = View.VISIBLE
            }
        }
        mostrarCamposDe(rgRol.checkedRadioButtonId)
        rgRol.setOnCheckedChangeListener { _, checkedId -> mostrarCamposDe(checkedId) }

        fun cargando(activo: Boolean) {
            btnCrearSala.isEnabled = !activo
            btnUnirme.isEnabled = !activo
            btnCrearSala.text = if (activo) "Creando cuenta…" else "Registrarme y crear mi sala"
            btnUnirme.text = if (activo) "Creando cuenta…" else "Unirme como mesero"
        }

        fun validarRegistro(rol: String) {
            val nombre = etNombre.text.toString().trim()
            val apellido = etApellido.text.toString().trim()
            // Firebase Authentication guarda el correo en minúsculas
            val correo = etCorreo.text.toString().trim().lowercase()
            val contrasena = etContrasena.text.toString()
            val telefono = etTelefono.text.toString().trim()
            val sala = etSala.text.toString().trim()

            if (nombre.isEmpty()) {
                etNombre.error = "Ingresa tu nombre"; etNombre.requestFocus(); return
            }
            if (apellido.isEmpty()) {
                etApellido.error = "Ingresa tu apellido"; etApellido.requestFocus(); return
            }
            if (!Patterns.EMAIL_ADDRESS.matcher(correo).matches()) {
                etCorreo.error = "Ingresa un correo válido"; etCorreo.requestFocus(); return
            }
            if (contrasena.length < 6) {
                etContrasena.error = "La contraseña debe tener al menos 6 caracteres"
                etContrasena.requestFocus(); return
            }
            if (!Regex("^\\d{10}$").matches(telefono)) {
                etTelefono.error = "El teléfono debe tener 10 dígitos"
                etTelefono.requestFocus(); return
            }
            if (rol == Reglas.ROL_MESERO && sala.isEmpty()) {
                etSala.error = "Escribe el código que te compartió tu administrador"
                etSala.requestFocus(); return
            }
            if (rol == Reglas.ROL_MESERO && !Reglas.codigoConFormatoValido(sala)) {
                etSala.error = "El código tiene el formato MESA seguido de 5 caracteres"
                etSala.requestFocus(); return
            }
            if (!cbPrivacidad.isChecked) {
                mostrarSnackbar("Debes aceptar el aviso de privacidad"); return
            }

            cargando(true)
            val alTerminar: (Result<Usuario>) -> Unit = { resultado ->
                cargando(false)
                resultado.onSuccess { usuario ->
                    if (usuario.esAdmin) mostrarCodigoYSalir(usuario)
                    else terminar(usuario)
                }.onFailure { mostrarSnackbar(it.mensaje()) }
            }
            if (rol == Reglas.ROL_ADMIN) {
                // Sala generada automáticamente (se puede renombrar después en «Salas»)
                val nombreSala = "Sala de $nombre $apellido"
                Repositorio.registrarAdmin(nombre, apellido, correo, contrasena, telefono, nombreSala, alTerminar)
            } else {
                Repositorio.registrarMesero(nombre, apellido, correo, contrasena, telefono, sala, alTerminar)
            }
        }

        btnCrearSala.setOnClickListener { validarRegistro(Reglas.ROL_ADMIN) }
        btnUnirme.setOnClickListener { validarRegistro(Reglas.ROL_MESERO) }
        tvVolverLogin.setOnClickListener { finish() }
    }

    // El administrador recibe el código de su sala para compartirlo con sus meseros
    private fun mostrarCodigoYSalir(usuario: Usuario) {
        Repositorio.obtenerSala(usuario.salaId) { r ->
            val codigo = r.getOrNull()?.codigo ?: ""
            MaterialAlertDialogBuilder(this)
                .setTitle("Tu sala está lista")
                .setMessage("Este es el código de tu sala. Compártelo con tus meseros para que se " +
                        "registren:\n\n$codigo\n\nTambién lo encuentras en Inicio y en «Salas».")
                .setCancelable(false)
                .setNeutralButton("Compartir") { _, _ ->
                    compartirTexto("Código de sala MesereArte",
                        "Únete a mi sala en MesereArte con el código: $codigo")
                    terminar(usuario)
                }
                .setPositiveButton("Continuar") { _, _ -> terminar(usuario) }
                .show()
        }
    }

    // Devuelve el resultado a Inicio de sesión (la sesión ya está abierta)
    private fun terminar(usuario: Usuario) {
        val resultado = Intent()
        resultado.putExtra(EXTRA_CORREO, usuario.correo)
        setResult(RESULT_OK, resultado)
        finish()
    }
}
