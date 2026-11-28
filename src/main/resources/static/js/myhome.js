function prepararFormulariosAcceso() {
    for (const formulario of document.querySelectorAll('form[data-renovar-csrf]')) {
        const campo = formulario.querySelector('input[type="hidden"][name="_csrf"]');
        if (!campo) continue;

        let renovando = false;
        let continuarEnvio = false;
        formulario.addEventListener('submit', async evento => {
            if (evento.defaultPrevented || continuarEnvio) return;
            evento.preventDefault();
            if (renovando) return;
            renovando = true;

            try {
                const respuesta = await fetch(formulario.dataset.renovarCsrf, {
                    mode: 'same-origin', cache: 'no-store',
                    headers: { Accept: 'application/json' },
                    signal: AbortSignal.timeout(15000)
                });
                if (respuesta.ok) {
                    const { parametro, token } = await respuesta.json();
                    if (parametro === campo.name && typeof token === 'string' && token) campo.value = token;
                }
            } catch {
                // Si el token caducó, el servidor volverá al formulario con un aviso.
            }

            continuarEnvio = true;
            try {
                formulario.requestSubmit(evento.submitter ?? undefined);
            } finally {
                continuarEnvio = false;
                renovando = false;
            }
        });
    }
}

function mostrarFotoAusente(imagen) {
    imagen.hidden = true;
    imagen.parentElement?.querySelector('.foto-ausente')?.removeAttribute('aria-hidden');
}

function abrirModalPendiente() {
    const identificador = document.querySelector('[data-modal-inicial]')?.dataset.modalInicial;
    if (!identificador || typeof bootstrap === 'undefined') return;
    const modal = document.getElementById(identificador);
    if (!modal) return;

    const accion = [...document.querySelectorAll('[data-bs-target]')]
        .find(boton => boton.dataset.bsTarget === '#' + identificador);
    modal.addEventListener('hidden.bs.modal', () => accion?.focus(), { once: true });
    modal.addEventListener('shown.bs.modal', () => modal.querySelector('[data-restaurar-foco]')?.focus(), { once: true });
    bootstrap.Modal.getOrCreateInstance(modal).show();
}

function prepararDialogoRechazo() {
    const dialogo = document.getElementById('rechazoAnuncio');
    if (!dialogo) return;

    const formulario = dialogo.querySelector('form');
    const motivo = formulario.elements.motivo;
    const titulo = dialogo.querySelector('[data-titulo-rechazo]');
    const error = dialogo.querySelector('[data-error-rechazo]');
    const idPrevio = dialogo.dataset.rechazoPrevio;
    const motivoPrevio = motivo.value;

    dialogo.addEventListener('show.bs.modal', evento => {
        const datos = evento.relatedTarget?.dataset;
        if (!datos?.idInmueble) {
            evento.preventDefault();
            return;
        }
        formulario.elements.idInmueble.value = datos.idInmueble;
        formulario.elements.versionInmueble.value = datos.versionInmueble;
        titulo.textContent = datos.tituloAnuncio || 'Anuncio #' + datos.idInmueble;
        const reintento = datos.idInmueble === idPrevio;
        motivo.value = reintento ? motivoPrevio : '';
        if (error) {
            error.hidden = !reintento;
            motivo.setAttribute('aria-describedby', reintento ? 'ayudaMotivoRechazo errorMotivoRechazo' : 'ayudaMotivoRechazo');
            if (reintento) motivo.setAttribute('aria-invalid', 'true');
            else motivo.removeAttribute('aria-invalid');
        }
    });
    dialogo.addEventListener('shown.bs.modal', () => motivo.focus());

    if (idPrevio) {
        const botones = document.querySelectorAll('[data-bs-target="#rechazoAnuncio"]');
        [...botones].find(boton => boton.dataset.idInmueble === idPrevio)?.click();
    }
}

function detallesConfirmacion(formulario) {
    const detalles = [formulario.dataset.confirmarDetalle];
    for (const campo of formulario.querySelectorAll('[data-confirmar-campo]')) {
        const valor = campo instanceof HTMLSelectElement ? campo.selectedOptions[0]?.textContent : campo.value;
        if (valor?.trim()) detalles.push(campo.dataset.confirmarCampo + ': ' + valor.trim());
    }
    const retiros = [...formulario.querySelectorAll('[data-confirmar-foto]:checked')]
        .map(foto => foto.dataset.confirmarFoto);
    if (retiros.length) {
        detalles.push(retiros.length === 1 ? `Foto que se retirará: ${retiros[0]}` : `Fotos que se retirarán: ${retiros.join(', ')}`);
    }
    return detalles.filter(Boolean).join('\n');
}

function prepararConfirmaciones() {
    const dialogo = document.getElementById('confirmarAccion');
    if (!dialogo?.showModal) return;

    const contenedor = dialogo.parentElement;
    const entradaClave = dialogo.querySelector('#confirmacionClave');
    const credencial = dialogo.querySelector('[data-confirmacion-credencial]');
    const cancelar = dialogo.querySelector('[data-cancelar-confirmacion]');
    const confirmar = dialogo.querySelector('[type="submit"]');
    const titulo = dialogo.querySelector('#tituloConfirmacion');
    const objeto = dialogo.querySelector('#objetoConfirmacion');
    const detalle = dialogo.querySelector('#detalleConfirmacion');
    const efecto = dialogo.querySelector('#efectoConfirmacion');
    let pendiente;
    let formularioConfirmado;

    document.addEventListener('submit', evento => {
        const formulario = evento.target;
        if (evento.defaultPrevented || formulario === formularioConfirmado || !formulario.matches('[data-confirmar]')) return;
        evento.preventDefault();
        if (dialogo.open) return;

        const datos = formulario.dataset;
        pendiente = { formulario, boton: evento.submitter, origen: evento.submitter ?? document.activeElement };
        confirmar.textContent = titulo.textContent = datos.confirmar;
        confirmar.classList.toggle('btn-danger', 'confirmarPeligro' in datos);
        confirmar.classList.toggle('btn-primary', !('confirmarPeligro' in datos));
        objeto.textContent = datos.confirmarObjeto ?? '';
        objeto.hidden = !objeto.textContent;
        detalle.textContent = detallesConfirmacion(formulario);
        detalle.hidden = !detalle.textContent;
        efecto.textContent = datos.confirmarEfecto;
        credencial.hidden = entradaClave.disabled = !('confirmarContrasena' in datos);
        entradaClave.required = !entradaClave.disabled;

        // Mantiene el foco dentro del modal de Bootstrap si el formulario ya está en uno.
        (formulario.closest('.modal') ?? contenedor).append(dialogo);
        dialogo.showModal();
        (entradaClave.disabled ? cancelar : entradaClave).focus();
    });

    cancelar.addEventListener('click', () => dialogo.close());
    dialogo.addEventListener('keydown', evento => {
        if (evento.key === 'Escape') evento.stopPropagation();
    });
    dialogo.addEventListener('close', () => {
        if (dialogo.open) return;
        entradaClave.value = '';
        pendiente?.origen?.focus({ preventScroll: true });
        pendiente = null;
    });

    dialogo.querySelector('form').addEventListener('submit', evento => {
        evento.preventDefault();
        const { formulario, boton } = pendiente;
        const enviarClave = eventoDatos => eventoDatos.formData.set('contrasenaActual', entradaClave.value);
        if (!entradaClave.disabled) formulario.addEventListener('formdata', enviarClave, { once: true });
        pendiente = null;
        dialogo.close();
        formularioConfirmado = formulario;
        try {
            formulario.requestSubmit(boton ?? undefined);
        } finally {
            formulario.removeEventListener('formdata', enviarClave);
            entradaClave.value = '';
            formularioConfirmado = null;
        }
    });
}

document.addEventListener('error', evento => {
    if (evento.target instanceof HTMLImageElement && evento.target.classList.contains('imagen-inmueble')) {
        mostrarFotoAusente(evento.target);
    }
}, true);
document.addEventListener('DOMContentLoaded', () => {
    prepararFormulariosAcceso();
    for (const imagen of document.querySelectorAll('.imagen-inmueble')) {
        if (imagen.complete && imagen.naturalWidth === 0) mostrarFotoAusente(imagen);
    }
    prepararEnlaceInvitacion();
    prepararMenuNavegacion();
    prepararDialogoRechazo();
    prepararConfirmaciones();
    prepararEnviosUnicos();
    const destino = [...document.querySelectorAll('[data-restaurar-foco]')]
        .find(elemento => !elemento.closest('.modal') && elemento.getClientRects().length);
    destino?.focus();
    abrirModalPendiente();
});

function prepararMenuNavegacion() {
    const menu = document.getElementById('menuPrincipal');
    const boton = document.querySelector('[aria-controls="menuPrincipal"]');
    if (!menu || !boton || typeof bootstrap === 'undefined') return;
    const cerrarMenu = () => {
        bootstrap.Collapse.getOrCreateInstance(menu, { toggle: false }).hide();
        boton.focus();
    };
    menu.closest('nav').addEventListener('keydown', evento => {
        if (evento.key !== 'Escape' || evento.defaultPrevented || boton.getAttribute('aria-expanded') !== 'true') return;
        evento.preventDefault();
        if (menu.classList.contains('collapsing')) {
            menu.addEventListener('shown.bs.collapse', cerrarMenu, { once: true });
            return;
        }
        cerrarMenu();
    });
}

function prepararEnviosUnicos() {
    document.addEventListener('submit', evento => {
        const formulario = evento.target;
        if (evento.defaultPrevented || !formulario.matches('[data-evitar-doble-envio]')) return;
        if (formulario.hasAttribute('aria-busy')) {
            evento.preventDefault();
            return;
        }
        formulario.setAttribute('aria-busy', 'true');
    });
    window.addEventListener('pageshow', () => {
        document.querySelectorAll('[data-evitar-doble-envio][aria-busy]').forEach(formulario => formulario.removeAttribute('aria-busy'));
    });
}

function prepararEnlaceInvitacion() {
    const campo = document.querySelector('[data-enlace-relativo]');
    if (!campo) return;
    campo.value = new URL(campo.dataset.enlaceRelativo, window.location.origin).href;
    const boton = document.querySelector('[data-copiar-enlace]');
    const estado = document.querySelector('[data-resultado-copia]');
    boton?.addEventListener('click', async () => {
        try {
            await navigator.clipboard.writeText(campo.value);
            if (estado) estado.textContent = 'Enlace copiado.';
        } catch {
            campo.focus();
            campo.select();
            if (estado) estado.textContent = 'Seleccionamos el enlace para que puedas copiarlo.';
        }
    });
}
