// Cloud Function OPCIONAL de MesereArte Móvil.
//
// Envía una notificación push (Firebase Cloud Messaging) cada vez que se crea
// un aviso en salas/{salaId}/notificaciones. Así el aviso llega aunque la app
// esté cerrada. Requiere el plan Blaze de Firebase.
//
// Sin esta función la app sigue funcionando: los avisos quedan en Firestore y
// el teléfono los muestra mientras la app está abierta o en segundo plano.
//
// Despliegue:  cd functions && npm install && cd .. && npx firebase-tools deploy --only functions
const { onDocumentCreated } = require('firebase-functions/v2/firestore')
const { initializeApp } = require('firebase-admin/app')
const { getFirestore } = require('firebase-admin/firestore')
const { getMessaging } = require('firebase-admin/messaging')

initializeApp()

exports.enviarPush = onDocumentCreated('salas/{salaId}/notificaciones/{avisoId}', async (evento) => {
  const aviso = evento.data?.data()
  if (!aviso || !aviso.destinatarioUid) return

  const perfil = await getFirestore().doc(`usuarios/${aviso.destinatarioUid}`).get()
  const token = perfil.get('fcmToken')
  if (!token) return

  try {
    // Solo «data»: la app arma la notificación con su canal, color e intent
    await getMessaging().send({
      token,
      android: { priority: 'high' },
      data: {
        avisoId: evento.params.avisoId,
        tipo: String(aviso.tipo || 'Aviso'),
        eventoId: String(aviso.eventoId || ''),
        eventoNombre: String(aviso.eventoNombre || ''),
        titulo: String(aviso.titulo || 'MesereArte'),
        mensaje: String(aviso.mensaje || '')
      }
    })
  } catch (error) {
    // Token vencido o desinstalado: se elimina para no reintentar
    if (error.code === 'messaging/registration-token-not-registered') {
      await perfil.ref.update({ fcmToken: require('firebase-admin/firestore').FieldValue.delete() })
    } else {
      console.error('No se pudo enviar el push', error)
    }
  }
})
