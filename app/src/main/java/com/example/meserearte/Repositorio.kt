package com.example.meserearte

import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import java.util.Date

// Error de una regla de negocio (se muestra tal cual al usuario)
class ErrorNegocio(mensaje: String) : Exception(mensaje)

// Convierte cualquier error de Firebase en un mensaje en español
fun Throwable.mensaje(): String {
    var actual: Throwable? = this
    while (actual != null) {
        if (actual is ErrorNegocio) return actual.message ?: "Operación no válida"
        actual = actual.cause
    }
    return when (this) {
        is FirebaseAuthWeakPasswordException -> "La contraseña es demasiado débil (mínimo 6 caracteres)"
        is FirebaseAuthUserCollisionException -> "Ya existe una cuenta con ese correo"
        is FirebaseAuthInvalidUserException -> "No existe una cuenta activa con ese correo"
        is FirebaseAuthInvalidCredentialsException -> "Correo o contraseña incorrectos"
        is FirebaseNetworkException -> "Sin conexión. Revisa tu internet e inténtalo de nuevo"
        is FirebaseTooManyRequestsException -> "Demasiados intentos. Espera unos minutos"
        is FirebaseAuthException ->
            if (errorCode == "ERROR_OPERATION_NOT_ALLOWED")
                "Activa el acceso con correo y contraseña en Firebase Console"
            else "No fue posible autenticarte (${errorCode})"
        is FirebaseFirestoreException -> when (code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "No tienes permiso para realizar esta operación"
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Sin conexión con la base de datos. Inténtalo de nuevo"
            FirebaseFirestoreException.Code.NOT_FOUND -> "El registro ya no existe"
            else -> "Error de la base de datos (${code.name})"
        }
        else -> message ?: "Ocurrió un error inesperado"
    }
}

// Entrega el resultado de una Task en el hilo principal, una sola vez
private fun <T, R> Task<T>.entregar(cb: (Result<R>) -> Unit, convertir: (T) -> R) {
    addOnCompleteListener { t ->
        val resultado = if (t.isSuccessful) {
            runCatching { convertir(t.result) }
        } else {
            Result.failure(t.exception ?: Exception("Operación fallida"))
        }
        cb(resultado)
    }
}

private fun ts(millis: Long) = Timestamp(Date(millis))

// Acceso a Firebase Authentication y Cloud Firestore.
//
// Estructura:
//   usuarios/{uid}                         perfil privado (rol, sala activa)
//   codigosSala/{CODIGO}                   código -> sala (para unirse)
//   salas/{s}                              sala del administrador
//   salas/{s}/miembros/{uid}               meseros de la sala (activo/inactivo)
//   salas/{s}/agendas/{uid}                horarios asignados (evita traslapes)
//   salas/{s}/eventos/{e}                  eventos con personal y capitán
//   salas/{s}/eventos/{e}/asistencias/{uid}
//   salas/{s}/incidencias/{id}
//   salas/{s}/reportes/{e}                 reporte final del capitán
//   salas/{s}/notificaciones/{id}          un documento por destinatario
object Repositorio {

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    private fun usuarios() = db.collection("usuarios")
    private fun codigos() = db.collection("codigosSala")
    private fun salas() = db.collection("salas")
    private fun sala(s: String) = salas().document(s)
    private fun miembros(s: String) = sala(s).collection("miembros")
    private fun agendas(s: String) = sala(s).collection("agendas")
    private fun eventos(s: String) = sala(s).collection("eventos")
    private fun incidencias(s: String) = sala(s).collection("incidencias")
    private fun reportes(s: String) = sala(s).collection("reportes")
    private fun notificaciones(s: String): CollectionReference = sala(s).collection("notificaciones")

    // =====================================================================
    // Autenticación y perfiles
    // =====================================================================

    fun cargarPerfil(uid: String, cb: (Result<Usuario>) -> Unit) {
        usuarios().document(uid).get().entregar(cb) { doc ->
            if (!doc.exists()) throw ErrorNegocio(
                "Tu cuenta no tiene perfil en MesereArte. Regístrate nuevamente."
            )
            Usuario.desde(doc)
        }
    }

    fun iniciarSesion(correo: String, contrasena: String, cb: (Result<Usuario>) -> Unit) {
        auth.signInWithEmailAndPassword(correo, contrasena).addOnCompleteListener { t ->
            val uid = if (t.isSuccessful) t.result?.user?.uid else null
            if (!t.isSuccessful || uid == null) {
                cb(Result.failure(t.exception ?: Exception("No fue posible iniciar sesión")))
                return@addOnCompleteListener
            }
            cargarPerfil(uid) { r ->
                r.onFailure { auth.signOut(); cb(Result.failure(it)) }
                r.onSuccess { usuario ->
                    if (usuario.esAdmin) {
                        cb(Result.success(usuario)); return@onSuccess
                    }
                    // Un mesero desactivado no puede entrar
                    miembros(usuario.salaId).document(uid).get().addOnCompleteListener { m ->
                        val activo = m.isSuccessful && m.result?.getBoolean("activo") == true
                        if (activo) cb(Result.success(usuario))
                        else {
                            auth.signOut()
                            cb(Result.failure(ErrorNegocio(
                                "Tu cuenta está desactivada en la sala. Contacta a tu administrador."
                            )))
                        }
                    }
                }
            }
        }
    }

    fun recuperarContrasena(correo: String, cb: (Result<Unit>) -> Unit) {
        auth.setLanguageCode("es")
        auth.sendPasswordResetEmail(correo).entregar(cb) { }
    }

    fun cerrarSesion() {
        auth.signOut()
        Sesion.limpiar()
    }

    // Si algo falla después de crear la cuenta, se borra para permitir reintentar
    private fun deshacerCuenta(error: Throwable, cb: (Result<Usuario>) -> Unit) {
        val cuenta = auth.currentUser
        if (cuenta == null) { cb(Result.failure(error)); return }
        cuenta.delete().addOnCompleteListener {
            auth.signOut()
            cb(Result.failure(error))
        }
    }

    private fun perfil(
        uid: String, nombre: String, apellido: String, correo: String,
        telefono: String, rol: String, salaId: String, codigo: String
    ): Map<String, Any> = mapOf(
        "nombre" to nombre,
        "apellido" to apellido,
        "correo" to correo,
        "telefono" to telefono,
        "rol" to rol,
        "salaId" to salaId,
        "codigoSala" to codigo,
        "recordatorios" to true,
        "creado" to FieldValue.serverTimestamp()
    ).also { require(uid.isNotEmpty()) }

    // Administrador: crea la cuenta, su sala con código único y su perfil
    fun registrarAdmin(
        nombre: String, apellido: String, correo: String, contrasena: String,
        telefono: String, nombreSala: String, cb: (Result<Usuario>) -> Unit
    ) {
        auth.createUserWithEmailAndPassword(correo, contrasena).addOnCompleteListener { t ->
            val uid = if (t.isSuccessful) t.result?.user?.uid else null
            if (!t.isSuccessful || uid == null) {
                cb(Result.failure(t.exception ?: Exception("No fue posible crear la cuenta")))
                return@addOnCompleteListener
            }
            crearSalaInterna(uid, nombreSala, 5) { codigo, salaId ->
                perfil(uid, nombre, apellido, correo, telefono, Reglas.ROL_ADMIN, salaId, codigo)
            }.addOnCompleteListener { r ->
                if (r.isSuccessful) {
                    cargarPerfil(uid) { p -> p.onSuccess { Sesion.usuario = it }; cb(p) }
                } else deshacerCuenta(r.exception ?: Exception("Error al crear la sala"), cb)
            }
        }
    }

    // Crea sala + código (+ perfil opcional) en una transacción.
    // Si el código ya existe se genera otro (hasta «intentos» veces).
    private fun crearSalaInterna(
        uid: String,
        nombreSala: String,
        intentos: Int,
        perfil: ((codigo: String, salaId: String) -> Map<String, Any>)?
    ): Task<String> {
        val salaRef = salas().document()
        val codigo = Reglas.generarCodigoSala()
        val codigoRef = codigos().document(codigo)
        return db.runTransaction { tx ->
            if (tx.get(codigoRef).exists()) throw ErrorNegocio("CODIGO_REPETIDO")
            tx.set(salaRef, mapOf(
                "nombre" to nombreSala,
                "codigo" to codigo,
                "adminUid" to uid,
                "activa" to true,
                "descripcion" to "",
                "creada" to FieldValue.serverTimestamp()
            ))
            tx.set(codigoRef, mapOf("salaId" to salaRef.id, "adminUid" to uid, "activa" to true))
            if (perfil != null) tx.set(usuarios().document(uid), perfil(codigo, salaRef.id))
            salaRef.id
        }.continueWithTask { t ->
            val repetido = t.exception?.message == "CODIGO_REPETIDO" ||
                    t.exception?.cause?.message == "CODIGO_REPETIDO"
            if (repetido && intentos > 1) crearSalaInterna(uid, nombreSala, intentos - 1, perfil)
            else t
        }
    }

    // Mesero: crea la cuenta y se une a la sala del código
    fun registrarMesero(
        nombre: String, apellido: String, correo: String, contrasena: String,
        telefono: String, codigoIngresado: String, cb: (Result<Usuario>) -> Unit
    ) {
        val codigo = Reglas.normalizarCodigo(codigoIngresado)
        auth.createUserWithEmailAndPassword(correo, contrasena).addOnCompleteListener { t ->
            val uid = if (t.isSuccessful) t.result?.user?.uid else null
            if (!t.isSuccessful || uid == null) {
                cb(Result.failure(t.exception ?: Exception("No fue posible crear la cuenta")))
                return@addOnCompleteListener
            }
            codigos().document(codigo).get().addOnCompleteListener { c ->
                val doc = if (c.isSuccessful) c.result else null
                val salaId = doc?.getString("salaId")
                if (!c.isSuccessful || doc == null || !doc.exists() ||
                    doc.getBoolean("activa") != true || salaId == null
                ) {
                    deshacerCuenta(
                        c.exception ?: ErrorNegocio("El código de sala no existe o ya no está activo"),
                        cb
                    )
                    return@addOnCompleteListener
                }
                val lote = db.batch()
                lote.set(
                    usuarios().document(uid),
                    perfil(uid, nombre, apellido, correo, telefono, Reglas.ROL_MESERO, salaId, codigo)
                )
                lote.set(miembros(salaId).document(uid), mapOf(
                    "nombre" to nombre,
                    "apellido" to apellido,
                    "correo" to correo,
                    "telefono" to telefono,
                    "rol" to Reglas.ROL_MESERO,
                    "activo" to true,
                    "codigoSala" to codigo,
                    "unido" to FieldValue.serverTimestamp()
                ))
                lote.commit().addOnCompleteListener { b ->
                    if (!b.isSuccessful) {
                        deshacerCuenta(b.exception ?: Exception("Error al unirse a la sala"), cb)
                        return@addOnCompleteListener
                    }
                    cargarPerfil(uid) { p ->
                        p.onSuccess { usuario ->
                            Sesion.usuario = usuario
                            avisarNuevoIntegrante(usuario)
                        }
                        cb(p)
                    }
                }
            }
        }
    }

    private fun avisarNuevoIntegrante(usuario: Usuario) {
        sala(usuario.salaId).get().addOnSuccessListener { s ->
            val admin = s.getString("adminUid") ?: return@addOnSuccessListener
            enviarNotificaciones(
                usuario.salaId, listOf(admin to "Administrador"), "Nuevo integrante", null,
                "Nuevo integrante: ${usuario.nombreCompleto}",
                "${usuario.nombreCompleto} (${usuario.correo}) se unió a tu sala."
            ) { }
        }
    }

    fun actualizarMiPerfil(
        nombre: String, apellido: String, telefono: String, recordatorios: Boolean,
        cb: (Result<Usuario>) -> Unit
    ) {
        val u = Sesion.usuario ?: run { cb(Result.failure(ErrorNegocio("Sesión expirada"))); return }
        val lote = db.batch()
        lote.update(usuarios().document(u.uid), mapOf(
            "nombre" to nombre, "apellido" to apellido,
            "telefono" to telefono, "recordatorios" to recordatorios
        ))
        if (!u.esAdmin) {
            lote.update(miembros(u.salaId).document(u.uid), mapOf(
                "nombre" to nombre, "apellido" to apellido, "telefono" to telefono
            ))
        }
        lote.commit().entregar(cb) {
            u.copy(nombre = nombre, apellido = apellido, telefono = telefono,
                recordatorios = recordatorios).also { Sesion.usuario = it }
        }
    }

    fun guardarTokenPush(token: String) {
        val uid = auth.currentUser?.uid ?: return
        usuarios().document(uid).update("fcmToken", token)
    }

    // =====================================================================
    // Salas
    // =====================================================================

    fun salasDelAdmin(cb: (Result<List<Sala>>) -> Unit) {
        salas().whereEqualTo("adminUid", Sesion.uid).get().entregar(cb) { q ->
            q.documents.map { Sala.desde(it) }.sortedBy { it.nombre.lowercase() }
        }
    }

    fun obtenerSala(salaId: String, cb: (Result<Sala>) -> Unit) {
        sala(salaId).get().entregar(cb) { Sala.desde(it) }
    }

    fun crearSala(nombre: String, cb: (Result<String>) -> Unit) {
        crearSalaInterna(Sesion.uid, nombre, 5, null).entregar(cb) { it }
    }

    fun actualizarSala(s: Sala, nombre: String, descripcion: String, activa: Boolean, cb: (Result<Unit>) -> Unit) {
        val lote = db.batch()
        lote.update(sala(s.id), mapOf("nombre" to nombre, "descripcion" to descripcion, "activa" to activa))
        lote.update(codigos().document(s.codigo), "activa", activa)
        lote.commit().entregar(cb) { }
    }

    // Genera un código nuevo; el anterior deja de funcionar
    fun regenerarCodigo(s: Sala, cb: (Result<String>) -> Unit) {
        val nuevo = Reglas.generarCodigoSala()
        val nuevoRef = codigos().document(nuevo)
        db.runTransaction { tx ->
            if (tx.get(nuevoRef).exists()) throw ErrorNegocio("Intenta de nuevo")
            tx.set(nuevoRef, mapOf("salaId" to s.id, "adminUid" to s.adminUid, "activa" to s.activa))
            tx.update(codigos().document(s.codigo), "activa", false)
            tx.update(sala(s.id), "codigo", nuevo)
            nuevo
        }.entregar(cb) { it }
    }

    // El administrador elige con qué sala trabaja
    fun cambiarSalaActiva(salaId: String, cb: (Result<Usuario>) -> Unit) {
        val u = Sesion.usuario ?: run { cb(Result.failure(ErrorNegocio("Sesión expirada"))); return }
        usuarios().document(u.uid).update("salaId", salaId).entregar(cb) {
            DatosEventos.lista.clear()
            u.copy(salaId = salaId).also { Sesion.usuario = it }
        }
    }

    // =====================================================================
    // Integrantes (meseros)
    // =====================================================================

    fun miembrosDeSala(salaId: String, cb: (Result<List<Mesero>>) -> Unit) {
        miembros(salaId).get().entregar(cb) { q ->
            q.documents.map { Mesero.desde(it, salaId) }.sortedBy { it.nombreCompleto.lowercase() }
        }
    }

    fun cambiarActivo(m: Mesero, activo: Boolean, cb: (Result<Unit>) -> Unit) {
        miembros(m.salaId).document(m.uid).update("activo", activo).entregar(cb) { }
    }

    fun actualizarMiembro(m: Mesero, nombre: String, apellido: String, telefono: String, cb: (Result<Unit>) -> Unit) {
        miembros(m.salaId).document(m.uid)
            .update(mapOf("nombre" to nombre, "apellido" to apellido, "telefono" to telefono))
            .entregar(cb) { }
    }

    // =====================================================================
    // Eventos
    // =====================================================================

    fun eventosDeSala(salaId: String, cb: (Result<List<Evento>>) -> Unit) {
        eventos(salaId).get().entregar(cb) { q ->
            q.documents.map { Evento.desde(it, salaId) }.sortedBy { it.inicio }
                .also { DatosEventos.reemplazar(it) }
        }
    }

    // Solo los eventos donde el mesero está asignado (las reglas no permiten más)
    fun misEventos(cb: (Result<List<Evento>>) -> Unit) {
        val salaId = Sesion.salaId
        eventos(salaId).whereArrayContains("personal", Sesion.uid).get().entregar(cb) { q ->
            q.documents.map { Evento.desde(it, salaId) }.sortedBy { it.inicio }
                .also { DatosEventos.reemplazar(it) }
        }
    }

    fun obtenerEvento(salaId: String, id: String, cb: (Result<Evento>) -> Unit) {
        eventos(salaId).document(id).get().entregar(cb) { doc ->
            if (!doc.exists()) throw ErrorNegocio("El evento ya no existe")
            Evento.desde(doc, salaId).also { DatosEventos.actualizar(it) }
        }
    }

    // Crea o edita un evento (los datos de personal no se tocan aquí)
    fun guardarEvento(evento: Evento, cb: (Result<Evento>) -> Unit) {
        val salaId = evento.salaId
        if (evento.fin <= evento.inicio) {
            cb(Result.failure(ErrorNegocio("La hora de fin debe ser posterior al inicio"))); return
        }
        // Regla de ubicación: no puede haber dos eventos en el mismo lugar el mismo día
        eventos(salaId).get().addOnCompleteListener { q ->
            if (!q.isSuccessful) {
                cb(Result.failure(q.exception ?: Exception("Error al validar el evento"))); return@addOnCompleteListener
            }
            val choque = q.result.documents.map { Evento.desde(it, salaId) }.firstOrNull {
                it.id != evento.id && Reglas.mismoLugarYDia(it.lugar, it.inicio, evento.lugar, evento.inicio)
            }
            if (choque != null) {
                cb(Result.failure(ErrorNegocio(
                    "Ya existe «${choque.nombre}» en ${choque.lugar} el mismo día"
                ))); return@addOnCompleteListener
            }
            if (evento.id.isEmpty()) crearEvento(evento, cb) else editarEvento(evento, cb)
        }
    }

    private fun datosEditables(e: Evento): Map<String, Any> = mapOf(
        "nombre" to e.nombre, "tipo" to e.tipo,
        "inicio" to ts(e.inicio), "fin" to ts(e.fin),
        "lugar" to e.lugar, "uniforme" to e.uniforme,
        "invitados" to e.invitados, "requeridos" to e.requeridos,
        "observaciones" to e.observaciones,
        "actualizado" to FieldValue.serverTimestamp()
    )

    private fun crearEvento(evento: Evento, cb: (Result<Evento>) -> Unit) {
        val ref = eventos(evento.salaId).document()
        val datos = evento.copy(
            personal = emptyList(), nombres = emptyMap(), respuestas = emptyMap(),
            capitanUid = "", requiereCapitan = false
        ).aMapa() + mapOf(
            "creadoPor" to Sesion.uid,
            "creado" to FieldValue.serverTimestamp(),
            "actualizado" to FieldValue.serverTimestamp()
        )
        ref.set(datos).entregar(cb) {
            evento.copy(id = ref.id).also { DatosEventos.actualizar(it) }
        }
    }

    // Si cambia el horario se revisan de nuevo los traslapes de todo el equipo
    private fun editarEvento(evento: Evento, cb: (Result<Evento>) -> Unit) {
        val salaId = evento.salaId
        val ref = eventos(salaId).document(evento.id)
        db.runTransaction { tx ->
            val actualDoc = tx.get(ref)
            if (!actualDoc.exists()) throw ErrorNegocio("El evento ya no existe")
            val actual = Evento.desde(actualDoc, salaId)
            val cambioHorario = actual.inicio != evento.inicio || actual.fin != evento.fin
            val activos = actual.personal.filter { actual.respuestas[it] != Reglas.RESP_NO_DISPONIBLE }

            if (cambioHorario) {
                val agendasLeidas = activos.associateWith { tx.get(agendas(salaId).document(it)) }
                for ((uid, doc) in agendasLeidas) {
                    val choque = Reglas.buscarTraslape(leerAgenda(doc), evento.id, evento.inicio, evento.fin)
                    if (choque != null) throw ErrorNegocio(
                        "${actual.nombres[uid] ?: "Un mesero"} tiene otro evento en el nuevo horario"
                    )
                }
                for (uid in activos) {
                    tx.set(agendas(salaId).document(uid), entradaAgenda(evento.id, evento.inicio, evento.fin),
                        SetOptions.merge())
                }
            }
            tx.update(ref, datosEditables(evento))
            actual.copy(
                nombre = evento.nombre, tipo = evento.tipo, inicio = evento.inicio, fin = evento.fin,
                lugar = evento.lugar, uniforme = evento.uniforme, invitados = evento.invitados,
                requeridos = evento.requeridos, observaciones = evento.observaciones
            )
        }.addOnCompleteListener { t ->
            if (!t.isSuccessful) { cb(Result.failure(t.exception ?: Exception("Error al guardar"))); return@addOnCompleteListener }
            val guardado = t.result
            DatosEventos.actualizar(guardado)
            // Aviso de cambio a todo el personal
            val destinatarios = guardado.personal.map { it to (guardado.nombres[it] ?: "") }
            enviarNotificaciones(
                salaId, destinatarios, "Cambio de evento", guardado,
                "Cambio en ${guardado.nombre}",
                "Se actualizaron los datos de ${guardado.nombre}: ${guardado.horario} en ${guardado.lugar}."
            ) { }
            cb(Result.success(guardado))
        }
    }

    fun eliminarEvento(evento: Evento, cb: (Result<Unit>) -> Unit) {
        val salaId = evento.salaId
        val ref = eventos(salaId).document(evento.id)
        ref.collection("asistencias").get().addOnCompleteListener { q ->
            val lote = db.batch()
            (if (q.isSuccessful) q.result?.documents else null)?.forEach { lote.delete(it.reference) }
            for (uid in evento.personal) {
                lote.set(agendas(salaId).document(uid),
                    mapOf("eventos" to mapOf(evento.id to FieldValue.delete())), SetOptions.merge())
            }
            lote.delete(ref)
            lote.commit().addOnCompleteListener { t ->
                if (!t.isSuccessful) { cb(Result.failure(t.exception ?: Exception("Error al eliminar"))); return@addOnCompleteListener }
                DatosEventos.lista.removeAll { it.id == evento.id }
                if (!evento.finalizado) {
                    enviarNotificaciones(
                        salaId, evento.personal.map { it to (evento.nombres[it] ?: "") },
                        "Evento cancelado", evento.copy(id = ""),
                        "Evento cancelado: ${evento.nombre}",
                        "El evento ${evento.nombre} (${evento.fecha}) fue cancelado."
                    ) { }
                }
                cb(Result.success(Unit))
            }
        }
    }

    private fun entradaAgenda(eventoId: String, inicio: Long, fin: Long) =
        mapOf("eventos" to mapOf(eventoId to mapOf("inicio" to ts(inicio), "fin" to ts(fin))))

    @Suppress("UNCHECKED_CAST")
    private fun leerAgenda(doc: com.google.firebase.firestore.DocumentSnapshot): Map<String, Pair<Long, Long>> {
        if (!doc.exists()) return emptyMap()
        val crudo = doc.get("eventos") as? Map<String, Map<String, Any?>> ?: return emptyMap()
        return crudo.mapNotNull { (id, v) ->
            val i = (v["inicio"] as? Timestamp)?.toDate()?.time
            val f = (v["fin"] as? Timestamp)?.toDate()?.time
            if (i == null || f == null) null else id to (i to f)
        }.toMap()
    }

    // =====================================================================
    // Asignación de personal y capitán (transacción: evita que dos dispositivos
    // asignen a la misma persona en horarios traslapados)
    // =====================================================================

    fun asignarPersonal(
        evento: Evento,
        seleccion: List<Mesero>,
        capitanUid: String,
        cb: (Result<Evento>) -> Unit
    ) {
        val nuevosUid = seleccion.map { it.uid }.distinct()
        Reglas.validarAsignacion(nuevosUid, capitanUid)?.let {
            cb(Result.failure(ErrorNegocio(it))); return
        }
        val salaId = evento.salaId
        val ref = eventos(salaId).document(evento.id)

        db.runTransaction { tx ->
            // ---- Lecturas (todas antes de cualquier escritura) ----
            val doc = tx.get(ref)
            if (!doc.exists()) throw ErrorNegocio("El evento ya no existe")
            val actual = Evento.desde(doc, salaId)
            if (actual.finalizado) throw ErrorNegocio("El evento ya finalizó")

            val agregados = nuevosUid.filter { it !in actual.personal }
            val retirados = actual.personal.filter { it !in nuevosUid }

            val miembrosLeidos = agregados.associateWith { tx.get(miembros(salaId).document(it)) }
            val agendasLeidas = agregados.associateWith { tx.get(agendas(salaId).document(it)) }

            // ---- Validaciones ----
            for (uid in agregados) {
                val m = miembrosLeidos.getValue(uid)
                val nombre = seleccion.first { it.uid == uid }.nombreCompleto
                if (!m.exists() || m.getBoolean("activo") != true)
                    throw ErrorNegocio("$nombre no está activo en la sala")
                val choque = Reglas.buscarTraslape(leerAgenda(agendasLeidas.getValue(uid)),
                    actual.id, actual.inicio, actual.fin)
                if (choque != null) throw ErrorNegocio(
                    "$nombre ya está asignado a otro evento en un horario que se traslapa"
                )
            }
            if (actual.respuestas[capitanUid] == Reglas.RESP_NO_DISPONIBLE)
                throw ErrorNegocio("El capitán elegido indicó que no está disponible")

            // ---- Escrituras ----
            val respuestas = nuevosUid.associateWith { actual.respuestas[it] ?: Reglas.RESP_PENDIENTE }
            val nombres = seleccion.associate { it.uid to it.nombreCompleto }
            tx.update(ref, mapOf(
                "personal" to nuevosUid,
                "nombres" to nombres,
                "respuestas" to respuestas,
                "capitanUid" to capitanUid,
                "requiereCapitan" to false,
                "actualizado" to FieldValue.serverTimestamp()
            ))
            for (uid in agregados) {
                tx.set(agendas(salaId).document(uid),
                    entradaAgenda(actual.id, actual.inicio, actual.fin), SetOptions.merge())
            }
            for (uid in retirados) {
                tx.set(agendas(salaId).document(uid),
                    mapOf("eventos" to mapOf(actual.id to FieldValue.delete())), SetOptions.merge())
            }
            Triple(
                actual.copy(personal = nuevosUid, nombres = nombres, respuestas = respuestas,
                    capitanUid = capitanUid, requiereCapitan = false),
                agregados,
                Pair(retirados.map { it to (actual.nombres[it] ?: "") }, actual.capitanUid)
            )
        }.addOnCompleteListener { t ->
            if (!t.isSuccessful) { cb(Result.failure(t.exception ?: Exception("Error al asignar"))); return@addOnCompleteListener }
            val (guardado, agregados, extra) = t.result
            val (retirados, capitanAnterior) = extra
            DatosEventos.actualizar(guardado)
            avisarAsignacion(guardado, agregados, retirados, capitanAnterior)
            cb(Result.success(guardado))
        }
    }

    private fun avisarAsignacion(
        e: Evento, agregados: List<String>, retirados: List<Pair<String, String>>, capitanAnterior: String
    ) {
        val nuevos = agregados.filter { it != e.capitanUid }.map { it to (e.nombres[it] ?: "") }
        enviarNotificaciones(
            e.salaId, nuevos, "Asignación", e, "Nueva asignación: ${e.nombre}",
            "Fuiste asignado a ${e.nombre} (${e.horario}) en ${e.lugar}. " +
                    "Capitán: ${e.capitanNombre}. Confirma tu disponibilidad."
        ) { }
        if (e.capitanUid != capitanAnterior || e.capitanUid in agregados) {
            enviarNotificaciones(
                e.salaId, listOf(e.capitanUid to e.capitanNombre), "Designación de capitán", e,
                "Eres capitán de ${e.nombre}",
                "Coordinarás a ${e.personal.size} meseros en ${e.nombre} (${e.horario}). " +
                        "Confirma tu disponibilidad."
            ) { }
        }
        enviarNotificaciones(
            e.salaId, retirados, "Asignación retirada", e, "Ya no estás asignado a ${e.nombre}",
            "El administrador modificó el equipo de ${e.nombre}."
        ) { }
    }

    // =====================================================================
    // Disponibilidad del mesero
    // =====================================================================

    fun responderDisponibilidad(evento: Evento, respuesta: String, cb: (Result<Evento>) -> Unit) {
        val salaId = evento.salaId
        val uid = Sesion.uid
        val ref = eventos(salaId).document(evento.id)
        val nombreMesero = Sesion.nombre

        db.runTransaction { tx ->
            val doc = tx.get(ref)
            if (!doc.exists()) throw ErrorNegocio("El evento ya no existe")
            val actual = Evento.desde(doc, salaId)
            if (uid !in actual.personal) throw ErrorNegocio("Ya no estás asignado a este evento")
            if (actual.finalizado) throw ErrorNegocio("El evento ya finalizó")
            val previa = actual.respuestas[uid] ?: Reglas.RESP_PENDIENTE
            if (previa == respuesta) return@runTransaction actual
            if (previa != Reglas.RESP_PENDIENTE) throw ErrorNegocio(
                "Ya respondiste «$previa». Pide al administrador que modifique tu asignación."
            )
            val adminUid = tx.get(sala(salaId)).getString("adminUid") ?: ""
            val agendaRef = agendas(salaId).document(uid)
            val agenda = tx.get(agendaRef)

            // Regla 6: un capitán no disponible deja de ser capitán
            val pierdeCapitania = respuesta == Reglas.RESP_NO_DISPONIBLE && actual.capitanUid == uid
            val cambios = mutableMapOf<String, Any>(
                "respuestas.$uid" to respuesta,
                "actualizado" to FieldValue.serverTimestamp()
            )
            if (pierdeCapitania) {
                cambios["capitanUid"] = ""
                cambios["requiereCapitan"] = true
            }
            tx.update(ref, cambios)
            if (respuesta == Reglas.RESP_NO_DISPONIBLE && leerAgenda(agenda).containsKey(actual.id)) {
                tx.update(agendaRef, "eventos.${actual.id}", FieldValue.delete())
            }

            // Regla 7: alerta al administrador
            if (adminUid.isNotEmpty()) {
                val (tipo, titulo, mensaje) = when {
                    pierdeCapitania -> Triple(
                        "Capitán requerido",
                        "Asigna un nuevo capitán: ${actual.nombre}",
                        "$nombreMesero era capitán de ${actual.nombre} (${actual.fecha}) " +
                                "e indicó que no está disponible."
                    )
                    respuesta == Reglas.RESP_NO_DISPONIBLE -> Triple(
                        "Disponibilidad",
                        "No disponible: ${actual.nombre}",
                        "$nombreMesero no podrá asistir a ${actual.nombre} (${actual.fecha})."
                    )
                    else -> Triple(
                        "Disponibilidad",
                        "Confirmación: ${actual.nombre}",
                        "$nombreMesero confirmó su asistencia a ${actual.nombre}."
                    )
                }
                tx.set(notificaciones(salaId).document(), datosNotificacion(
                    adminUid, "Administrador", tipo, actual, titulo, mensaje
                ))
            }
            val nuevasRespuestas = actual.respuestas + (uid to respuesta)
            if (pierdeCapitania) actual.copy(respuestas = nuevasRespuestas, capitanUid = "", requiereCapitan = true)
            else actual.copy(respuestas = nuevasRespuestas)
        }.entregar(cb) { it.also { e -> DatosEventos.actualizar(e) } }
    }

    // =====================================================================
    // Asistencias (capitán)
    // =====================================================================

    fun asistencias(evento: Evento, cb: (Result<List<RegistroAsistencia>>) -> Unit) {
        eventos(evento.salaId).document(evento.id).collection("asistencias").get().entregar(cb) { q ->
            val guardadas = q.documents.associate { it.id to RegistroAsistencia.desde(it) }
            // Se muestran todos los meseros que confirmaron, tengan o no registro
            evento.personal
                .filter { evento.respuestas[it] == Reglas.RESP_CONFIRMADO }
                .map { uid ->
                    guardadas[uid] ?: RegistroAsistencia(uid, evento.nombres[uid] ?: "", 0, "")
                }
                .sortedBy { it.nombre.lowercase() }
        }
    }

    fun guardarAsistencias(evento: Evento, registros: List<RegistroAsistencia>, cb: (Result<Unit>) -> Unit) {
        val lote = db.batch()
        val coleccion = eventos(evento.salaId).document(evento.id).collection("asistencias")
        for (r in registros) {
            lote.set(coleccion.document(r.uid), mapOf(
                "nombre" to r.nombre,
                "estado" to r.estadoTexto,
                "hora" to r.hora,
                "registradoPor" to Sesion.uid,
                "actualizado" to FieldValue.serverTimestamp()
            ))
        }
        lote.commit().entregar(cb) { }
    }

    // =====================================================================
    // Incidencias
    // =====================================================================

    fun incidenciasDeSala(salaId: String, cb: (Result<List<Incidencia>>) -> Unit) {
        incidencias(salaId).get().entregar(cb) { q ->
            q.documents.map { Incidencia.desde(it) }.sortedByDescending { it.fecha }
        }
    }

    fun incidenciasPropias(cb: (Result<List<Incidencia>>) -> Unit) {
        incidencias(Sesion.salaId).whereEqualTo("reportadaPor", Sesion.uid).get().entregar(cb) { q ->
            q.documents.map { Incidencia.desde(it) }.sortedByDescending { it.fecha }
        }
    }

    fun registrarIncidencia(
        evento: Evento, meseroUid: String, descripcion: String, gravedad: String,
        cb: (Result<Unit>) -> Unit
    ) {
        incidencias(evento.salaId).document().set(mapOf(
            "eventoId" to evento.id,
            "eventoNombre" to evento.nombre,
            "meseroUid" to meseroUid,
            "meseroNombre" to (evento.nombres[meseroUid] ?: ""),
            "descripcion" to descripcion,
            "gravedad" to gravedad,
            "fecha" to FieldValue.serverTimestamp(),
            "reportadaPor" to Sesion.uid,
            "reportadaPorNombre" to Sesion.nombre
        )).entregar(cb) { }
    }

    // =====================================================================
    // Reporte final del capitán
    // =====================================================================

    fun reportesDeSala(salaId: String, cb: (Result<List<Reporte>>) -> Unit) {
        reportes(salaId).get().entregar(cb) { q -> q.documents.map { Reporte.desde(it) } }
    }

    fun reportesComoCapitan(cb: (Result<List<Reporte>>) -> Unit) {
        reportes(Sesion.salaId).whereEqualTo("capitanUid", Sesion.uid).get().entregar(cb) { q ->
            q.documents.map { Reporte.desde(it) }
        }
    }

    fun obtenerReporte(evento: Evento, cb: (Result<Reporte?>) -> Unit) {
        reportes(evento.salaId).document(evento.id).get().entregar(cb) { doc ->
            if (doc.exists()) Reporte.desde(doc) else null
        }
    }

    fun guardarReporte(
        evento: Evento,
        registros: List<RegistroAsistencia>,
        evaluaciones: Map<String, Evaluacion>,
        comentarios: String,
        enviar: Boolean,
        cb: (Result<Unit>) -> Unit
    ) {
        if (enviar) {
            val presentes = registros.filter { it.estado == 1 || it.estado == 2 }.map { it.uid }
            val faltan = Reglas.faltanEvaluaciones(presentes, evento.capitanUid,
                evaluaciones.mapValues { Triple(it.value.desempeno, it.value.puntualidad, it.value.actitud) })
            if (faltan.isNotEmpty()) {
                val nombres = faltan.joinToString { evento.nombres[it] ?: it }
                cb(Result.failure(ErrorNegocio("Falta evaluar a: $nombres"))); return
            }
            if (registros.any { it.estado == 0 }) {
                cb(Result.failure(ErrorNegocio("Registra la asistencia de todo el equipo antes de enviar"))); return
            }
        }
        val datos = mapOf(
            "eventoId" to evento.id,
            "eventoNombre" to evento.nombre,
            "inicio" to ts(evento.inicio),
            "lugar" to evento.lugar,
            "capitanUid" to Sesion.uid,
            "capitanNombre" to Sesion.nombre,
            "estado" to if (enviar) Reglas.REPORTE_ENVIADO else Reglas.REPORTE_BORRADOR,
            "total" to registros.size,
            "asistencias" to registros.count { it.estado == 1 },
            "retardos" to registros.count { it.estado == 2 },
            "inasistencias" to registros.count { it.estado == 3 },
            "evaluaciones" to evaluaciones.mapValues { (_, e) ->
                mapOf("nombre" to e.nombre, "desempeno" to e.desempeno,
                    "puntualidad" to e.puntualidad, "actitud" to e.actitud, "uniforme" to e.uniforme)
            },
            "comentarios" to comentarios,
            "actualizado" to FieldValue.serverTimestamp(),
            "enviado" to if (enviar) FieldValue.serverTimestamp() else null
        )
        reportes(evento.salaId).document(evento.id).set(datos).addOnCompleteListener { t ->
            if (!t.isSuccessful) { cb(Result.failure(t.exception ?: Exception("Error al guardar"))); return@addOnCompleteListener }
            if (enviar) {
                sala(evento.salaId).get().addOnSuccessListener { s ->
                    val admin = s.getString("adminUid") ?: return@addOnSuccessListener
                    enviarNotificaciones(
                        evento.salaId, listOf(admin to "Administrador"), "Reporte final", evento,
                        "Reporte final: ${evento.nombre}",
                        "${Sesion.nombre} envió el reporte final de ${evento.nombre}."
                    ) { }
                }
            }
            cb(Result.success(Unit))
        }
    }

    // =====================================================================
    // Notificaciones (un documento por destinatario)
    // =====================================================================

    private fun datosNotificacion(
        destinatarioUid: String, destinatarioNombre: String, tipo: String,
        evento: Evento?, titulo: String, mensaje: String
    ): Map<String, Any> = mapOf(
        "destinatarioUid" to destinatarioUid,
        "destinatarioNombre" to destinatarioNombre,
        "remitenteUid" to Sesion.uid,
        "remitenteNombre" to Sesion.nombre.ifEmpty { "MesereArte" },
        "tipo" to tipo,
        "eventoId" to (evento?.id ?: ""),
        "eventoNombre" to (evento?.nombre ?: ""),
        "titulo" to titulo.take(120),
        "mensaje" to mensaje.take(1000),
        "fecha" to FieldValue.serverTimestamp(),
        "leido" to false
    )

    fun enviarNotificaciones(
        salaId: String,
        destinatarios: List<Pair<String, String>>,
        tipo: String,
        evento: Evento?,
        titulo: String,
        mensaje: String,
        cb: (Result<Int>) -> Unit
    ) {
        val unicos = destinatarios.filter { it.first.isNotEmpty() && it.first != Sesion.uid }
            .distinctBy { it.first }
        if (unicos.isEmpty()) { cb(Result.success(0)); return }
        // Un lote admite 500 escrituras; los equipos son mucho menores
        val lote = db.batch()
        for ((uid, nombre) in unicos.take(450)) {
            lote.set(notificaciones(salaId).document(),
                datosNotificacion(uid, nombre, tipo, evento, titulo, mensaje))
        }
        lote.commit().entregar(cb) { unicos.size }
    }

    fun bandeja(cb: (Result<List<Aviso>>) -> Unit) {
        notificaciones(Sesion.salaId).whereEqualTo("destinatarioUid", Sesion.uid).get().entregar(cb) { q ->
            q.documents.map { Aviso.desde(it) }.sortedByDescending { it.fecha }
        }
    }

    fun enviadas(cb: (Result<List<Aviso>>) -> Unit) {
        notificaciones(Sesion.salaId).whereEqualTo("remitenteUid", Sesion.uid).get().entregar(cb) { q ->
            q.documents.map { Aviso.desde(it) }.sortedByDescending { it.fecha }
        }
    }

    fun marcarLeido(aviso: Aviso, cb: (Result<Unit>) -> Unit) {
        notificaciones(Sesion.salaId).document(aviso.id).update("leido", true).entregar(cb) { }
    }

    fun marcarTodosLeidos(avisos: List<Aviso>, cb: (Result<Unit>) -> Unit) {
        val pendientes = avisos.filter { !it.leido }
        if (pendientes.isEmpty()) { cb(Result.success(Unit)); return }
        val lote = db.batch()
        pendientes.take(450).forEach {
            lote.update(notificaciones(Sesion.salaId).document(it.id), "leido", true)
        }
        lote.commit().entregar(cb) { }
    }

    // Referencia usada por el escucha en tiempo real
    internal fun consultaNoLeidos(salaId: String, uid: String) =
        notificaciones(salaId).whereEqualTo("destinatarioUid", uid).whereEqualTo("leido", false)
}
