(() => {
    const conversacion = document.querySelector('[data-chat-url]');
    if (!conversacion) return;

    let historial = conversacion.querySelector('[data-chat-mensajes]');
    const estado = conversacion.querySelector('[data-chat-estado]');
    const formulario = conversacion.querySelector('[data-chat-escribir]');
    const cerrado = conversacion.querySelector('[data-chat-cerrado]');
    const antes = conversacion.dataset.chatAntes;
    let actualizando = false;

    historial.scrollTop = historial.scrollHeight;

    function editandoReporte() {
        return historial.querySelector('details[open]') !== null || historial.contains(document.activeElement);
    }

    function versionMensajes(elemento) {
        return Array.from(elemento.querySelectorAll('[data-mensaje]'),
            mensaje => mensaje.dataset.mensaje + ':' + mensaje.dataset.estado).join(',');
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
                headers: { Accept: 'text/html', [conversacion.dataset.chatCabecera]: conversacion.dataset.chatToken },
                body: antes ? new URLSearchParams({ antes }) : undefined
            });
            if (respuesta.redirected || respuesta.status === 403 || respuesta.status === 404) {
                window.clearInterval(intervalo);
                mostrarEstado('Vuelve a abrir Mensajes para actualizar esta conversación.');
                return;
            }
            if (!respuesta.ok) throw new Error('Actualización no disponible');
            if (antes) {
                window.clearInterval(intervalo);
                mostrarEstado('');
                return;
            }
            const plantilla = document.createElement('template');
            plantilla.innerHTML = await respuesta.text();
            const nuevo = plantilla.content.querySelector('[data-chat-mensajes]');
            if (!nuevo) throw new Error('Historial no disponible');
            if (editandoReporte()) return;

            const puedeEnviar = nuevo.dataset.puedeEnviar === 'true';
            formulario.hidden = !puedeEnviar;
            cerrado.hidden = puedeEnviar;
            if (versionMensajes(historial) !== versionMensajes(nuevo)) {
                const cercaDelFinal = historial.scrollHeight - historial.scrollTop - historial.clientHeight < 80;
                const posicion = historial.scrollTop;
                historial.replaceWith(nuevo);
                historial = nuevo;
                historial.scrollTop = cercaDelFinal ? historial.scrollHeight : posicion;
            }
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
