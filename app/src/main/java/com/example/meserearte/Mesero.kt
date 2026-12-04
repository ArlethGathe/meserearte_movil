package com.example.meserearte

import com.google.firebase.firestore.DocumentSnapshot

// Integrante de una sala: salas/{salaId}/miembros/{uid}
// (los datos privados de la cuenta viven en usuarios/{uid})
data class Mesero(
    val uid: String,
    val nombre: String,
    val apellido: String,
    val correo: String,
    val telefono: String,
    val salaId: String,
    val activo: Boolean,
    var eventos: Int = 0
) {
    val nombreCompleto: String get() = "$nombre $apellido".trim()

    companion object {
        fun desde(doc: DocumentSnapshot, salaId: String) = Mesero(
            uid = doc.id,
            nombre = doc.getString("nombre") ?: "",
            apellido = doc.getString("apellido") ?: "",
            correo = doc.getString("correo") ?: "",
            telefono = doc.getString("telefono") ?: "",
            salaId = salaId,
            activo = doc.getBoolean("activo") ?: false
        )
    }
}

// Perfil de la cuenta: usuarios/{uid}
data class Usuario(
    val uid: String,
    val nombre: String,
    val apellido: String,
    val correo: String,
    val telefono: String,
    val rol: String,
    val salaId: String,
    val recordatorios: Boolean
) {
    val nombreCompleto: String get() = "$nombre $apellido".trim()
    val esAdmin: Boolean get() = rol == Reglas.ROL_ADMIN

    companion object {
        fun desde(doc: DocumentSnapshot) = Usuario(
            uid = doc.id,
            nombre = doc.getString("nombre") ?: "",
            apellido = doc.getString("apellido") ?: "",
            correo = doc.getString("correo") ?: "",
            telefono = doc.getString("telefono") ?: "",
            rol = doc.getString("rol") ?: "",
            salaId = doc.getString("salaId") ?: "",
            recordatorios = doc.getBoolean("recordatorios") ?: true
        )
    }
}

// Sala de trabajo de un administrador: salas/{salaId}
data class Sala(
    val id: String,
    val nombre: String,
    val codigo: String,
    val adminUid: String,
    val activa: Boolean,
    val descripcion: String
) {
    companion object {
        fun desde(doc: DocumentSnapshot) = Sala(
            id = doc.id,
            nombre = doc.getString("nombre") ?: "",
            codigo = doc.getString("codigo") ?: "",
            adminUid = doc.getString("adminUid") ?: "",
            activa = doc.getBoolean("activa") ?: true,
            descripcion = doc.getString("descripcion") ?: ""
        )
    }
}
