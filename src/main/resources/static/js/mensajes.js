(() => {
    const conversacion = document.querySelector('[data-chat-url]');
    if (!conversacion) return;

    const historial = conversacion.querySelector('[data-chat-mensajes]');
    const lista = historial.querySelector('[data-chat-lista]');
    const vacio = historial.querySelector('[data-chat-vacio]');
    const anteriores = historial.querySelector('[data-chat-anteriores]');
    const plantilla = conversacion.querySelector('[data-chat-fila]')?.content.firstElementChild;
    const contraparte = conversacion.querySelector('#titulo-hilo-chat').textContent;
    const estado = conversacion.querySelector('[data-chat-estado]');
    const formulario = conversacion.querySelector('[data-chat-escribir]');
    const cerrado = conversacion.querySelector('[data-chat-cerrado]');
    const antes = conversacion.dataset.chatAntes;
    let actualizando = false;

    historial.scrollTop = historial.scrollHeight;

    function editandoReporte() {
        return historial.querySelector('details[open]') !== null || historial.contains(document.activeElement);
    }

    function estadoMensaje(mensaje) {
        return mensaje.contenido == null ? 'retirado' : mensaje.reportado ? 'reportado' : 'visible';
    }

    function construirMensaje(mensaje) {
        const fila = plantilla.cloneNode(true);
        const retirado = mensaje.contenido == null;
        fila.dataset.mensaje = mensaje.id;
        fila.dataset.estado = estadoMensaje(mensaje);
        fila.classList.toggle('chat-mensaje-propio', mensaje.propio);
        fila.querySelector('strong').textContent = mensaje.propio ? 'Tú' : contraparte;
        fila.querySelector('.chat-mensaje-meta span').textContent = mensaje.fecha + ' (Lima)';
        const texto = fila.querySelector('.chat-texto');
        texto.textContent = mensaje.contenido ?? '';
        texto.hidden = retirado;
        fila.querySelector('.chat-retirado').hidden = !retirado;
        fila.querySelector('.chat-reporte-hecho').hidden = mensaje.propio || !mensaje.reportado || retirado;
        const reporte = fila.querySelector('.chat-reportar');
        if (mensaje.propio || mensaje.reportado || retirado) {
            reporte.remove();
        } else {
            const idMotivo = 'motivo-chat-' + mensaje.id;
            reporte.querySelector('summary').setAttribute('aria-label', 'Reportar mensaje de ' + contraparte + ', ' + mensaje.fecha);
            reporte.querySelector('[name="mensaje"]').value = mensaje.id;
            reporte.querySelector('label').htmlFor = idMotivo;
            reporte.querySelector('select').id = idMotivo;
        }
        return fila;
    }

    function mostrarMensajes(datos) {
        formulario.hidden = !datos.puedeEnviar;
        cerrado.hidden = datos.puedeEnviar;
        historial.dataset.puedeEnviar = String(datos.puedeEnviar);
        const versionActual = Array.from(lista.children, fila => fila.dataset.mensaje + ':' + fila.dataset.estado).join(',');
        const versionNueva = datos.mensajes.map(mensaje => mensaje.id + ':' + estadoMensaje(mensaje)).join(',');
        if (versionActual !== versionNueva) {
            const posicion = historial.scrollTop;
            const cercaDelFinal = historial.scrollHeight - posicion - historial.clientHeight < 80;
            lista.replaceChildren(...datos.mensajes.map(construirMensaje));
            lista.hidden = datos.mensajes.length === 0;
            vacio.hidden = !lista.hidden;
            historial.scrollTop = cercaDelFinal ? historial.scrollHeight : posicion;
        }
        const ruta = new URL(anteriores.href);
        ruta.searchParams.delete('antes');
        if (datos.anteriores != null) ruta.searchParams.set('antes', datos.anteriores);
        anteriores.href = ruta;
        anteriores.hidden = datos.anteriores == null;
        anteriores.closest('nav').hidden = anteriores.hidden;
    }

    function mostrarEstado(texto) {
        if (estado.textContent === texto) return;
        estado.textContent = texto;
        estado.hidden = !texto;
    }

    async function actualizar() {
        if (actualizando || document.hidden || editandoReporte()) return;
        actualizando = true;
        try {
            const respuesta = await fetch(conversacion.dataset.chatUrl, {
                method: 'POST',
                cache: 'no-store',
                mode: 'same-origin',
                redirect: 'manual',
                headers: { Accept: 'application/json', [conversacion.dataset.chatCabecera]: conversacion.dataset.chatToken },
                body: antes ? new URLSearchParams({ antes }) : undefined
            });
            if (respuesta.type === 'opaqueredirect' || respuesta.status === 403 || respuesta.status === 404) {
                window.clearInterval(intervalo);
                mostrarEstado('Vuelve a abrir Mensajes para actualizar esta conversación.');
                return;
            }
            if (!respuesta.ok || respuesta.headers.get('Content-Type')?.split(';')[0] !== 'application/json') {
                throw new Error('Actualización no disponible');
            }
            if (antes) {
                window.clearInterval(intervalo);
                mostrarEstado('');
                return;
            }
            const datos = await respuesta.json();
            if (editandoReporte()) return;
            mostrarMensajes(datos);
            mostrarEstado('');
        } catch {
            mostrarEstado('No se pudo actualizar. My Home volverá a intentarlo.');
        } finally {
            actualizando = false;
        }
    }

    const intervalo = window.setInterval(actualizar, 5000);
    actualizar();
})();
function prepararEnvioChat(formulario) {
    const editor = formulario.elements.contenido;
    const boton = formulario.querySelector('button[type="submit"]');
    const aviso = document.getElementById('error-envio-chat');
    if (!editor || !boton || !aviso) return;

    function avisar(mensaje, invalido = false) {
        aviso.hidden = !mensaje;
        aviso.textContent = mensaje;
        editor.setAttribute('aria-describedby', mensaje ? 'ayuda-chat error-envio-chat' : 'ayuda-chat');
        if (invalido) editor.setAttribute('aria-invalid', 'true');
        else editor.removeAttribute('aria-invalid');
    }

    formulario.addEventListener('submit', async evento => {
        evento.preventDefault();
        if (formulario.hasAttribute('aria-busy')) return;
        formulario.setAttribute('aria-busy', 'true');
        boton.disabled = true;
        editor.readOnly = true;
        boton.textContent = 'Enviando…';
        avisar('');
        let navegando = false;
        try {
            const respuesta = await fetch(formulario.action, {
                method: 'POST', mode: 'same-origin', cache: 'no-store',
                headers: { Accept: 'application/json', 'X-MyHome-Chat': 'json' },
                body: new URLSearchParams(new FormData(formulario)),
                signal: AbortSignal.timeout(15000)
            });
            if (respuesta.redirected || respuesta.status === 401 || respuesta.status === 403) {
                avisar('La sesión o el acceso al chat caducó. Tu mensaje sigue en el editor.');
                return;
            }
            const datos = await respuesta.json().catch(() => null);
            if (respuesta.ok && datos?.destino?.startsWith('/?vista=mensajes&')) {
                navegando = true;
                window.location.assign(datos.destino);
                return;
            }
            avisar(datos?.detail || 'No se pudo confirmar el envío. Comprueba la conversación antes de reenviar.',
                respuesta.status === 400);
        } catch {
            avisar('Se interrumpió la conexión. Tu mensaje sigue en el editor. Comprueba si llegó antes de reenviarlo.');
        } finally {
            if (!navegando) {
                formulario.removeAttribute('aria-busy');
                boton.disabled = false;
                editor.readOnly = false;
                boton.textContent = 'Enviar';
                editor.focus();
            }
        }
    });
}

document.addEventListener('DOMContentLoaded', () => document.querySelectorAll('[data-chat-escribir]').forEach(prepararEnvioChat));
