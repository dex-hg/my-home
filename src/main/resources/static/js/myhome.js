function ajustarPerfilPublicacion() {
    const perfil = document.getElementById('publicacionPerfil');
    const hijos = document.getElementById('publicacionHijos');
    if (!perfil || !hijos) return;

    const actualizar = () => {
        const sinHijos = perfil.value === 'Pareja o persona sola';
        hijos.readOnly = sinHijos;
        hijos.min = sinHijos ? '0' : '1';
        if (sinHijos) hijos.value = '0';
        else if (hijos.value === '0') hijos.value = '';
    };
    perfil.addEventListener('change', actualizar);
    actualizar();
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
        if (error) error.hidden = !reintento;
    });
    dialogo.addEventListener('shown.bs.modal', () => motivo.focus());

    if (idPrevio) {
        const botones = document.querySelectorAll('[data-bs-target="#rechazoAnuncio"]');
        [...botones].find(boton => boton.dataset.idInmueble === idPrevio)?.click();
    }
}

document.addEventListener('error', evento => {
    if (evento.target instanceof HTMLImageElement && evento.target.classList.contains('imagen-inmueble')) {
        mostrarFotoAusente(evento.target);
    }
}, true);
document.addEventListener('DOMContentLoaded', () => {
    for (const imagen of document.querySelectorAll('.imagen-inmueble')) {
        if (imagen.complete && imagen.naturalWidth === 0) mostrarFotoAusente(imagen);
    }
    prepararEnlaceInvitacion();
    prepararDialogoRechazo();
    ajustarPerfilPublicacion();
    abrirModalPendiente();
});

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
