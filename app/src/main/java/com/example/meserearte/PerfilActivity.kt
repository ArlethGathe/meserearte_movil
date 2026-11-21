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

// Vista 13: perfil del mesero
class PerfilActivity : AppCompatActivity() {

    private lateinit var etNombre: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_perfil)
        findViewById<View>(R.id.perfilRoot).ajustarBarrasDelSistema()
        configurarBarraMesero(0)

        etNombre = findViewById(R.id.etPerfilNombre)
        val swRecordatorios = findViewById<MaterialSwitch>(R.id.swRecordatorios)

        val nombre = Almacen.nombrePerfil(this)
        etNombre.setText(nombre)
        swRecordatorios.isChecked = Almacen.recordatoriosActivos(this)
        mostrarCabecera(nombre)

        // Resumen con los datos de la aplicación
        val asignados = DatosEventos.asignadosAlMesero()
        val confirmados = asignados.count { it.disponibilidad == EstadoEvento.CONFIRMADA }
        val sinLeer = Almacen.leerAvisos(this).count { !it.leido }
        findViewById<TextView>(R.id.tvPerfilAsignados).text =
            "Eventos asignados: ${asignados.size}"
        findViewById<TextView>(R.id.tvPerfilConfirmados).text =
            "Eventos confirmados: $confirmados"
        findViewById<TextView>(R.id.tvPerfilSinLeer).text =
            "Avisos sin leer: $sinLeer"

        findViewById<Button>(R.id.btnGuardarPerfil).setOnClickListener {
            val nuevo = etNombre.text.toString().trim()
            if (nuevo.isEmpty()) {
                etNombre.requestFocus()
                mostrarSnackbar("Escribe tu nombre")
                return@setOnClickListener
            }
            Almacen.guardarNombrePerfil(this, nuevo)
            Almacen.guardarRecordatorios(this, swRecordatorios.isChecked)
            mostrarCabecera(nuevo)
            mostrarSnackbar("Perfil actualizado")
        }

        findViewById<Button>(R.id.btnPerfilCerrarSesion).setOnClickListener {
            confirmarCerrarSesion()
        }
    }

    // Iniciales, nombre y correo en la parte superior
    private fun mostrarCabecera(nombre: String) {
        findViewById<TextView>(R.id.tvAvatar).text = nombre
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "M" }
        findViewById<TextView>(R.id.tvPerfilNombre).text = nombre
        findViewById<TextView>(R.id.tvPerfilCorreo).text =
            Almacen.correoActual(this).ifEmpty { "Sin correo" }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_mesero, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        manejarMenuMesero(item) || super.onOptionsItemSelected(item)
}
