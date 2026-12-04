// Pruebas de seguridad de firestore.rules con el emulador de Firebase.
//
// Ejecutar desde la raíz del proyecto (requiere Java 11+ y Node 18+):
//   npm --prefix tests/reglas install
//   npx firebase-tools emulators:exec --only firestore --project demo-meserearte "npm --prefix tests/reglas test"
//
// Escenario: sala A (admin «adminA», meseros «ana», «beto», «caro»)
//            sala B (admin «adminB», mesero «zoe»)

import { test, before, after, beforeEach } from 'node:test'
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { dirname, resolve } from 'node:path'
import {
  initializeTestEnvironment, assertFails, assertSucceeds
} from '@firebase/rules-unit-testing'
import {
  doc, getDoc, setDoc, updateDoc, deleteField, collection, query, where, getDocs,
  writeBatch, serverTimestamp, Timestamp, runTransaction
} from 'firebase/firestore'

const aqui = dirname(fileURLToPath(import.meta.url))
let env

const hora = 3600 * 1000
const ahora = Date.now()
const ts = (ms) => Timestamp.fromMillis(ms)

function bd(uid) {
  return env.authenticatedContext(uid, { email: `${uid}@prueba.mx` }).firestore()
}

const eventoBase = (extra = {}) => ({
  nombre: 'Boda', tipo: 'Boda', inicio: ts(ahora - hora), fin: ts(ahora + 5 * hora),
  lugar: 'Hacienda', uniforme: 'Blanco', invitados: 100, requeridos: 3, observaciones: '',
  personal: ['ana', 'beto'], nombres: { ana: 'Ana', beto: 'Beto' },
  respuestas: { ana: 'Pendiente', beto: 'Pendiente' },
  capitanUid: 'ana', requiereCapitan: false, creadoPor: 'adminA',
  creado: ts(ahora - 48 * hora), actualizado: ts(ahora - 48 * hora), ...extra
})

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-meserearte',
    firestore: { rules: readFileSync(resolve(aqui, '../../firestore.rules'), 'utf8') }
  })
})

after(async () => { await env.cleanup() })

beforeEach(async () => {
  await env.clearFirestore()
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore()
    const miembro = (s, uid, activo = true, codigo = 'MESAAAAAA') => setDoc(doc(db, `salas/${s}/miembros/${uid}`), {
      nombre: uid, apellido: 'X', correo: `${uid}@prueba.mx`, telefono: '5512345678',
      rol: 'mesero', activo, codigoSala: codigo, unido: ts(ahora)
    })
    await setDoc(doc(db, 'salas/A'), { nombre: 'Sala A', codigo: 'MESAAAAAA', adminUid: 'adminA', activa: true, descripcion: '', creada: ts(ahora) })
    await setDoc(doc(db, 'salas/B'), { nombre: 'Sala B', codigo: 'MESABBBBB', adminUid: 'adminB', activa: true, descripcion: '', creada: ts(ahora) })
    await setDoc(doc(db, 'codigosSala/MESAAAAAA'), { salaId: 'A', adminUid: 'adminA', activa: true })
    await setDoc(doc(db, 'codigosSala/MESABBBBB'), { salaId: 'B', adminUid: 'adminB', activa: true })
    await setDoc(doc(db, 'codigosSala/MESAVIEJO'), { salaId: 'A', adminUid: 'adminA', activa: false })
    for (const u of ['ana', 'beto', 'caro']) {
      await setDoc(doc(db, `usuarios/${u}`), { nombre: u, apellido: 'X', correo: `${u}@prueba.mx`, telefono: '', rol: 'mesero', salaId: 'A', codigoSala: 'MESAAAAAA', recordatorios: true, creado: ts(ahora) })
      await miembro('A', u)
    }
    await setDoc(doc(db, 'usuarios/zoe'), { nombre: 'zoe', apellido: 'X', correo: 'zoe@prueba.mx', telefono: '', rol: 'mesero', salaId: 'B', codigoSala: 'MESABBBBB', recordatorios: true, creado: ts(ahora) })
    await miembro('B', 'zoe', true, 'MESABBBBB')
    await setDoc(doc(db, 'usuarios/adminA'), { nombre: 'Admin', apellido: 'A', correo: 'adminA@prueba.mx', telefono: '', rol: 'administrador', salaId: 'A', codigoSala: 'MESAAAAAA', recordatorios: true, creado: ts(ahora) })
    await setDoc(doc(db, 'salas/A/eventos/e1'), eventoBase())
    await setDoc(doc(db, 'salas/A/eventos/e2'), eventoBase({ nombre: 'XV', personal: ['caro'], nombres: { caro: 'Caro' }, respuestas: { caro: 'Pendiente' }, capitanUid: 'caro' }))
    await setDoc(doc(db, 'salas/A/agendas/ana'), { eventos: { e1: { inicio: ts(ahora - hora), fin: ts(ahora + 5 * hora) } } })
  })
})

// ------------------------------------------------------------- registro

test('un administrador nuevo crea sala, código y perfil en una transacción', async () => {
  const db = bd('nuevoAdmin')
  await assertSucceeds(runTransaction(db, async (tx) => {
    await tx.get(doc(db, 'codigosSala/MESANUEVA'))
    tx.set(doc(db, 'salas/N'), { nombre: 'Nueva', codigo: 'MESANUEVA', adminUid: 'nuevoAdmin', activa: true, descripcion: '', creada: serverTimestamp() })
    tx.set(doc(db, 'codigosSala/MESANUEVA'), { salaId: 'N', adminUid: 'nuevoAdmin', activa: true })
    tx.set(doc(db, 'usuarios/nuevoAdmin'), { nombre: 'N', apellido: 'A', correo: 'nuevoAdmin@prueba.mx', telefono: '5512345678', rol: 'administrador', salaId: 'N', codigoSala: 'MESANUEVA', recordatorios: true, creado: serverTimestamp() })
  }))
})

test('un mesero se registra con un código activo', async () => {
  const db = bd('dani')
  const lote = writeBatch(db)
  lote.set(doc(db, 'usuarios/dani'), { nombre: 'Dani', apellido: 'M', correo: 'dani@prueba.mx', telefono: '5512345678', rol: 'mesero', salaId: 'A', codigoSala: 'MESAAAAAA', recordatorios: true, creado: serverTimestamp() })
  lote.set(doc(db, 'salas/A/miembros/dani'), { nombre: 'Dani', apellido: 'M', correo: 'dani@prueba.mx', telefono: '5512345678', rol: 'mesero', activo: true, codigoSala: 'MESAAAAAA', unido: serverTimestamp() })
  await assertSucceeds(lote.commit())
})

test('no se puede registrar con un código desactivado', async () => {
  const db = bd('eli')
  const lote = writeBatch(db)
  lote.set(doc(db, 'usuarios/eli'), { nombre: 'Eli', apellido: 'M', correo: 'eli@prueba.mx', telefono: '', rol: 'mesero', salaId: 'A', codigoSala: 'MESAVIEJO', recordatorios: true, creado: serverTimestamp() })
  lote.set(doc(db, 'salas/A/miembros/eli'), { nombre: 'Eli', apellido: 'M', correo: 'eli@prueba.mx', telefono: '', rol: 'mesero', activo: true, codigoSala: 'MESAVIEJO', unido: serverTimestamp() })
  await assertFails(lote.commit())
})

test('no se puede usar el código de una sala para entrar a otra', async () => {
  const db = bd('fer')
  await assertFails(setDoc(doc(db, 'usuarios/fer'), { nombre: 'F', apellido: 'M', correo: 'fer@prueba.mx', telefono: '', rol: 'mesero', salaId: 'B', codigoSala: 'MESAAAAAA', recordatorios: true, creado: serverTimestamp() }))
})

test('nadie se registra como administrador de una sala ajena', async () => {
  const db = bd('intruso')
  await assertFails(setDoc(doc(db, 'usuarios/intruso'), { nombre: 'I', apellido: 'X', correo: 'intruso@prueba.mx', telefono: '', rol: 'administrador', salaId: 'A', codigoSala: 'MESAAAAAA', recordatorios: true, creado: serverTimestamp() }))
})

// ------------------------------------------------------------- privilegios

test('un mesero no puede cambiar su rol ni su sala', async () => {
  const db = bd('ana')
  await assertFails(updateDoc(doc(db, 'usuarios/ana'), { rol: 'administrador' }))
  await assertFails(updateDoc(doc(db, 'usuarios/ana'), { salaId: 'B' }))
  await assertSucceeds(updateDoc(doc(db, 'usuarios/ana'), { telefono: '5598765432' }))
})

test('un mesero no puede crear una sala para volverse administrador', async () => {
  const db = bd('ana')
  await assertFails(runTransaction(db, async (tx) => {
    tx.set(doc(db, 'salas/X'), { nombre: 'Mía', codigo: 'MESAXXXXX', adminUid: 'ana', activa: true, descripcion: '', creada: serverTimestamp() })
    tx.set(doc(db, 'codigosSala/MESAXXXXX'), { salaId: 'X', adminUid: 'ana', activa: true })
  }))
})

test('un mesero no puede activarse a sí mismo ni a otros', async () => {
  await assertFails(updateDoc(doc(bd('ana'), 'salas/A/miembros/ana'), { activo: false }))
  await assertFails(updateDoc(doc(bd('ana'), 'salas/A/miembros/beto'), { nombre: 'Otro' }))
  await assertSucceeds(updateDoc(doc(bd('adminA'), 'salas/A/miembros/beto'), { activo: false }))
})

test('un mesero desactivado pierde el acceso a la sala', async () => {
  await env.withSecurityRulesDisabled((ctx) => updateDoc(doc(ctx.firestore(), 'salas/A/miembros/beto'), { activo: false }))
  await assertFails(getDoc(doc(bd('beto'), 'salas/A/eventos/e1')))
})

// ------------------------------------------------------------- aislamiento

test('nadie lee información de salas ajenas', async () => {
  await assertFails(getDoc(doc(bd('zoe'), 'salas/A')))
  await assertFails(getDocs(collection(bd('zoe'), 'salas/A/miembros')))
  await assertFails(getDoc(doc(bd('zoe'), 'salas/A/eventos/e1')))
  await assertFails(getDocs(collection(bd('adminB'), 'salas/A/eventos')))
  await assertFails(getDoc(doc(bd('ana'), 'usuarios/beto')))
})

test('un mesero solo consulta los eventos a los que está asignado', async () => {
  const db = bd('ana')
  await assertSucceeds(getDocs(query(collection(db, 'salas/A/eventos'), where('personal', 'array-contains', 'ana'))))
  await assertFails(getDocs(collection(db, 'salas/A/eventos')))
  await assertFails(getDoc(doc(db, 'salas/A/eventos/e2')))
})

// ------------------------------------------------------------- eventos y capitán

test('reglas 1 y 2: con personal debe haber capitán y debe ser del equipo', async () => {
  const db = bd('adminA')
  await assertFails(updateDoc(doc(db, 'salas/A/eventos/e1'), { capitanUid: '' }))
  await assertFails(updateDoc(doc(db, 'salas/A/eventos/e1'), { capitanUid: 'caro' }))
  await assertSucceeds(updateDoc(doc(db, 'salas/A/eventos/e1'), { capitanUid: 'beto' }))
})

test('un mesero no puede crear ni editar eventos', async () => {
  const db = bd('ana')
  await assertFails(setDoc(doc(db, 'salas/A/eventos/nuevo'), eventoBase({ personal: [], nombres: {}, respuestas: {}, capitanUid: '' })))
  await assertFails(updateDoc(doc(db, 'salas/A/eventos/e1'), { nombre: 'Cambiado' }))
})

test('el mesero responde una sola vez y solo por sí mismo', async () => {
  const db = bd('beto')
  await assertFails(updateDoc(doc(db, 'salas/A/eventos/e1'), { 'respuestas.ana': 'Confirmado' }))
  await assertSucceeds(updateDoc(doc(db, 'salas/A/eventos/e1'), { 'respuestas.beto': 'Confirmado', actualizado: serverTimestamp() }))
  await assertFails(updateDoc(doc(db, 'salas/A/eventos/e1'), { 'respuestas.beto': 'No disponible' }))
})

test('regla 6: el capitán «No disponible» debe dejar la capitanía', async () => {
  const db = bd('ana')
  await assertFails(updateDoc(doc(db, 'salas/A/eventos/e1'), { 'respuestas.ana': 'No disponible' }))
  await assertSucceeds(updateDoc(doc(db, 'salas/A/eventos/e1'), {
    'respuestas.ana': 'No disponible', capitanUid: '', requiereCapitan: true, actualizado: serverTimestamp()
  }))
})

test('un mesero no puede nombrarse capitán', async () => {
  await assertFails(updateDoc(doc(bd('beto'), 'salas/A/eventos/e1'), { 'respuestas.beto': 'Confirmado', capitanUid: 'beto' }))
})

test('el mesero solo quita eventos de su agenda', async () => {
  const db = bd('ana')
  await assertSucceeds(updateDoc(doc(db, 'salas/A/agendas/ana'), { 'eventos.e1': deleteField() }))
  await assertFails(setDoc(doc(db, 'salas/A/agendas/ana'), { eventos: { e9: { inicio: ts(ahora), fin: ts(ahora + hora) } } }))
})

// ------------------------------------------------------------- asistencias y reporte

test('solo el capitán del evento registra asistencias de quienes confirmaron', async () => {
  await env.withSecurityRulesDisabled((ctx) => updateDoc(doc(ctx.firestore(), 'salas/A/eventos/e1'), { 'respuestas.beto': 'Confirmado' }))
  const registro = (uid) => ({ nombre: 'Beto', estado: 'Asistencia', hora: '17:50', registradoPor: uid, actualizado: serverTimestamp() })
  await assertSucceeds(setDoc(doc(bd('ana'), 'salas/A/eventos/e1/asistencias/beto'), registro('ana')))
  await assertFails(setDoc(doc(bd('beto'), 'salas/A/eventos/e1/asistencias/beto'), registro('beto')))
  await assertFails(setDoc(doc(bd('caro'), 'salas/A/eventos/e1/asistencias/beto'), registro('caro')))
  // ana aún no confirma: no se le registra asistencia
  await assertFails(setDoc(doc(bd('ana'), 'salas/A/eventos/e1/asistencias/ana'), { ...registro('ana'), nombre: 'Ana' }))
})

test('el reporte enviado ya no se puede modificar', async () => {
  const db = bd('ana')
  const reporte = (estado) => ({
    eventoId: 'e1', eventoNombre: 'Boda', inicio: ts(ahora - hora), lugar: 'Hacienda', capitanUid: 'ana',
    capitanNombre: 'Ana', estado, total: 2, asistencias: 2, retardos: 0, inasistencias: 0,
    evaluaciones: {}, comentarios: '', actualizado: serverTimestamp(), enviado: null
  })
  await assertSucceeds(setDoc(doc(db, 'salas/A/reportes/e1'), reporte('Borrador')))
  await assertSucceeds(setDoc(doc(db, 'salas/A/reportes/e1'), reporte('Enviado')))
  await assertFails(setDoc(doc(db, 'salas/A/reportes/e1'), reporte('Borrador')))
  await assertFails(setDoc(doc(bd('beto'), 'salas/A/reportes/e1'), { ...reporte('Borrador'), capitanUid: 'beto' }))
  await assertSucceeds(getDoc(doc(bd('adminA'), 'salas/A/reportes/e1')))
})

// ------------------------------------------------------------- notificaciones

const aviso = (de, para, eventoId = '') => ({
  destinatarioUid: para, destinatarioNombre: '', remitenteUid: de, remitenteNombre: '',
  tipo: 'Aviso', eventoId, eventoNombre: '', titulo: 'Hola', mensaje: 'Mensaje',
  fecha: serverTimestamp(), leido: false
})

test('notificaciones: quién puede escribir a quién', async () => {
  const col = (uid) => doc(collection(bd(uid), 'salas/A/notificaciones'))
  await assertSucceeds(setDoc(col('adminA'), aviso('adminA', 'beto')))
  await assertSucceeds(setDoc(col('beto'), aviso('beto', 'adminA')))          // alerta al admin
  await assertSucceeds(setDoc(col('ana'), aviso('ana', 'beto', 'e1')))        // capitán a su equipo
  await assertFails(setDoc(col('beto'), aviso('beto', 'caro')))               // mesero a mesero
  await assertFails(setDoc(col('caro'), aviso('caro', 'ana', 'e2')))          // ana no es de e2
  await assertFails(setDoc(col('beto'), aviso('ana', 'adminA')))              // suplantar remitente
  await assertFails(setDoc(doc(collection(bd('zoe'), 'salas/A/notificaciones')), aviso('zoe', 'adminA')))
})

test('solo el destinatario marca su aviso como leído', async () => {
  await env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), 'salas/A/notificaciones/n1'),
    { ...aviso('adminA', 'beto'), fecha: ts(ahora) }))
  await assertFails(updateDoc(doc(bd('caro'), 'salas/A/notificaciones/n1'), { leido: true }))
  await assertFails(updateDoc(doc(bd('beto'), 'salas/A/notificaciones/n1'), { titulo: 'x' }))
  await assertSucceeds(updateDoc(doc(bd('beto'), 'salas/A/notificaciones/n1'), { leido: true }))
  await assertSucceeds(getDocs(query(collection(bd('beto'), 'salas/A/notificaciones'), where('destinatarioUid', '==', 'beto'))))
  await assertFails(getDocs(collection(bd('beto'), 'salas/A/notificaciones')))
})
