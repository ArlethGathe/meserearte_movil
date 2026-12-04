package com.example.meserearte

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth

class LoginActivity : AppCompatActivity() {

    private lateinit var btnAdmin: Button
    private lateinit var btnMesero: Button
    private lateinit var progreso: ProgressBar

    // Resultado de la pantalla de registro: la cuenta ya quedó creada y con sesión
    private val registroLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { resultado ->
        if (resultado.resultCode == RESULT_OK) {
            val usuario = Sesion.usuario
            if (usuario != null) {
                Almacen.guardarRecordar(this, true)
                abrirInicio(usuario)
            } else {
                val correo = resultado.data?.getStringExtra(EXTRA_CORREO) ?: ""
                findViewById<EditText>(R.id.etCorreo).setText(correo)
                mostrarSnackbar("Cuenta creada. Ya puedes iniciar sesión")
            }
        }
    }

    // Abre la pantalla principal del rol y cierra el inicio de sesión
    private fun abrirInicio(usuario: Usuario) {
        Sesion.usuario = usuario
        Notificaciones.escuchar(applicationContext, usuario)
        val destino = if (usuario.esAdmin) PanelAdminActivity::class.java
        else InicioMeseroActivity::class.java

        val intent = Intent(this, destino)
        intent.putExtra(EXTRA_CORREO, usuario.correo)
        startActivity(intent)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Sesión persistente de Firebase: si el usuario pidió recordarla, entra directo
        val cuenta = FirebaseAuth.getInstance().currentUser
        if (cuenta != null && !Almacen.recordarSesion(this)) {
            Repositorio.cerrarSesion()
        }

        setContentView(R.layout.activity_login)
        findViewById<View>(R.id.loginRoot).ajustarBarrasDelSistema()

        val rgRol = findViewById<RadioGroup>(R.id.rgRol)
        val etCorreo = findViewById<EditText>(R.id.etCorreo)
        val etContrasena = findViewById<EditText>(R.id.etContrasena)
        val cbRecordar = findViewById<CheckBox>(R.id.cbRecordar)
        btnAdmin = findViewById(R.id.btnEntrarAdmin)
        btnMesero = findViewById(R.id.btnEntrarMesero)
        progreso = findViewById(R.id.pbLogin)
        val tvRegistro = findViewById<TextView>(R.id.tvRegistro)

        etCorreo.setText(Almacen.ultimoCorreo(this))

        if (FirebaseAuth.getInstance().currentUser != null) {
            cargando(true)
            Repositorio.cargarPerfil(FirebaseAuth.getInstance().currentUser!!.uid) { r ->
                cargando(false)
                r.onSuccess { abrirInicio(it) }
                    .onFailure { Repositorio.cerrarSesion() }
            }
        }

        // Cambiar botón según el rol seleccionado
        rgRol.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == R.id.rbAdministrador) {
                btnAdmin.visibility = View.VISIBLE
                btnMesero.visibility = View.GONE
            } else if (checkedId == R.id.rbMesero) {
                btnAdmin.visibility = View.GONE
                btnMesero.visibility = View.VISIBLE
            }
        }

        // Validar los campos y autenticar con Firebase
        fun validarAcceso(rol: String) {
            val correo = etCorreo.text.toString().trim().lowercase()
            val contrasena = etContrasena.text.toString()

            if (!Patterns.EMAIL_ADDRESS.matcher(correo).matches()) {
                etCorreo.requestFocus()
                mostrarSnackbar("Ingresa un correo válido")
                return
            }
            if (contrasena.length < 6) {
                etContrasena.requestFocus()
                mostrarSnackbar("La contraseña debe tener al menos 6 caracteres")
                return
            }

            cargando(true)
            Repositorio.iniciarSesion(correo, contrasena) { resultado ->
                cargando(false)
                resultado.onSuccess { usuario ->
                    // El rol viene de Firestore, no del botón elegido
                    if (usuario.rol != rol) {
                        Repositorio.cerrarSesion()
                        val real = if (usuario.esAdmin) "administrador" else "mesero"
                        mostrarSnackbar("Esta cuenta es de $real. Elige ese rol para entrar")
                        return@onSuccess
                    }
                    Almacen.guardarRecordar(this, cbRecordar.isChecked)
                    Almacen.guardarUltimoCorreo(this, correo)
                    abrirInicio(usuario)
                }.onFailure { mostrarSnackbar(it.mensaje()) }
            }
        }

        btnAdmin.setOnClickListener { validarAcceso(Reglas.ROL_ADMIN) }
        btnMesero.setOnClickListener { validarAcceso(Reglas.ROL_MESERO) }

        findViewById<TextView>(R.id.tvOlvideContrasena).setOnClickListener {
            recuperarContrasena(etCorreo.text.toString().trim())
        }

        tvRegistro.setOnClickListener {
            registroLauncher.launch(Intent(this, RegistroActivity::class.java))
        }
    }

    private fun cargando(activo: Boolean) {
        progreso.visibility = if (activo) View.VISIBLE else View.GONE
        btnAdmin.isEnabled = !activo
        btnMesero.isEnabled = !activo
    }

    // Firebase envía un correo con el enlace para crear una nueva contraseña
    private fun recuperarContrasena(correoInicial: String) {
        val campo = EditText(this).apply {
            hint = "Correo de tu cuenta"
            setSingleLine()
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS or
                    android.text.InputType.TYPE_CLASS_TEXT
            setText(correoInicial)
        }
        val contenedor = android.widget.FrameLayout(this).apply {
            val margen = (20 * resources.displayMetrics.density).toInt()
            setPadding(margen, 0, margen, 0)
            addView(campo)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Recuperar contraseña")
            .setMessage("Te enviaremos un enlace para restablecerla.")
            .setView(contenedor)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Enviar") { _, _ ->
                val correo = campo.text.toString().trim()
                if (!Patterns.EMAIL_ADDRESS.matcher(correo).matches()) {
                    mostrarSnackbar("Ingresa un correo válido")
                    return@setPositiveButton
                }
                Repositorio.recuperarContrasena(correo) { r ->
                    // Mismo mensaje exista o no la cuenta (no se revela qué correos existen)
                    r.onSuccess {
                        mostrarSnackbar("Si el correo está registrado, recibirás el enlace en unos minutos")
                    }.onFailure { mostrarSnackbar(it.mensaje()) }
                }
            }
            .show()
    }
}
