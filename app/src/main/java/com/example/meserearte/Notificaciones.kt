package com.example.meserearte

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

object Notificaciones {

    const val CANAL_RECORDATORIOS = "recordatorios_eventos"

    private var escucha: ListenerRegistration? = null
    private var uidEscuchado: String? = null

    // Desde Android 8.0 toda notificación debe pertenecer a un canal
    fun crearCanal(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canal = NotificationChannel(
                CANAL_RECORDATORIOS,
                "Avisos de MesereArte",
                NotificationManager.IMPORTANCE_HIGH
            )
            canal.description = "Asignaciones, cambios de eventos, disponibilidad y avisos del equipo"
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(canal)
        }
    }

    private fun permitido(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    // Pantalla que se abre al tocar el aviso, según el rol del usuario
    private fun destino(context: Context, eventoId: String): Intent {
        val usuario = Sesion.usuario
        val intent = when {
            usuario?.esAdmin == true -> Intent(context, NotificacionesAdminActivity::class.java)
            eventoId.isNotEmpty() -> Intent(context, EventosAsignadosActivity::class.java)
                .putExtra(EXTRA_EVENTO_ID, eventoId)
            else -> Intent(context, NotificacionesMeseroActivity::class.java)
        }
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        return intent
    }

    // Muestra la notificación del sistema (si el permiso está concedido)
    @SuppressLint("MissingPermission")
    fun mostrar(
        context: Context,
        idAviso: String,
        tipo: String,
        eventoId: String,
        eventoNombre: String,
        titulo: String,
        mensaje: String
    ) {
        if (!permitido(context)) return
        val id = idAviso.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context, id, destino(context, eventoId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val subtitulo = if (eventoNombre.isEmpty()) tipo else "$tipo · $eventoNombre"
        val notificacion = NotificationCompat.Builder(context, CANAL_RECORDATORIOS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.burgundy))
            .setContentTitle(titulo)
            .setContentText(mensaje)
            .setSubText(subtitulo)
            .setStyle(NotificationCompat.BigTextStyle().bigText(mensaje))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notificacion)
    }

    // Escucha en tiempo real los avisos no leídos del usuario. Mientras la app
    // está abierta o en segundo plano, cada aviso nuevo que llega desde otro
    // teléfono se muestra como notificación del sistema.
    fun escuchar(context: Context, usuario: Usuario) {
        if (uidEscuchado == usuario.uid && escucha != null) return
        detener()
        if (usuario.salaId.isEmpty()) return
        uidEscuchado = usuario.uid
        val app = context.applicationContext
        escucha = Repositorio.consultaNoLeidos(usuario.salaId, usuario.uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                for (cambio in snapshot.documentChanges) {
                    if (cambio.type != DocumentChange.Type.ADDED) continue
                    val aviso = Aviso.desde(cambio.document)
                    if (Almacen.avisoYaMostrado(app, aviso.id)) continue
                    Almacen.marcarAvisoMostrado(app, aviso.id)
                    // Los avisos antiguos (más de 2 días) solo quedan en la bandeja
                    if (System.currentTimeMillis() - aviso.fecha > 2 * 86_400_000L) continue
                    mostrar(app, aviso.id, aviso.tipo, aviso.eventoId, aviso.evento,
                        aviso.titulo, aviso.mensaje)
                }
            }
        // Token para notificaciones push con la app cerrada (Cloud Function)
        FirebaseMessaging.getInstance().token.addOnSuccessListener { Repositorio.guardarTokenPush(it) }
    }

    fun detener() {
        escucha?.remove()
        escucha = null
        uidEscuchado = null
    }
}

// Recibe las notificaciones push de Firebase Cloud Messaging.
// Los mensajes los envía la Cloud Function de la carpeta functions/
// cada vez que se crea un documento en salas/{s}/notificaciones.
class MesereArteMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        Repositorio.guardarTokenPush(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val datos = message.data
        val id = datos["avisoId"] ?: message.messageId ?: System.currentTimeMillis().toString()
        // Si el escucha en tiempo real ya lo mostró, no se duplica
        if (Almacen.avisoYaMostrado(this, id)) return
        Almacen.marcarAvisoMostrado(this, id)
        Notificaciones.mostrar(
            this, id,
            datos["tipo"] ?: "Aviso",
            datos["eventoId"] ?: "",
            datos["eventoNombre"] ?: "",
            datos["titulo"] ?: message.notification?.title ?: "MesereArte",
            datos["mensaje"] ?: message.notification?.body ?: ""
        )
    }
}
